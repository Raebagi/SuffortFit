import {mkdir, readFile, rename, writeFile} from "node:fs/promises";
import {setTimeout as pause} from "node:timers/promises";
import {canReuseOlderEntries} from "./ansan-refresh.mjs";

const boards = ["WWW13", "B0214", "B0517", "B0231"];
const directory = ".supportfit/ansan";
const offline = process.argv.includes("--from-cache");
const resume = process.argv.includes("--resume") || offline;
const recent = process.argv.includes("--recent");
if (recent && resume) throw Error("최근 목록은 캐시와 함께 사용할 수 없습니다.");

async function fetchPage(board, page) {
    const url = new URL("https://www.ansan.go.kr/www/common/bbs/selectPageListBbs.do");
    url.searchParams.set("bbs_code", board);
    url.searchParams.set("currentPage", page);
    const response = await fetch(url, {
        headers: {"User-Agent": "SupportFit/0.1"},
        signal: AbortSignal.timeout(20000),
        redirect: "error"
    });
    if (!response.ok) throw Error("HTTP " + response.status);
    const html = await response.text();
    const info = html.match(/총\s*<em[^>]*>([\d,]+)<\/em>건[^]*?class="em_b_black">(\d+)<\/em>\s*\/\s*(\d+)\s*페이지/);
    if (!info || Number(info[2]) !== page) throw Error("페이지 번호 불일치 " + page);
    const rows = [];
    for (const [, row] of html.matchAll(/<tr\b[^>]*>([\s\S]*?)<\/tr>/gi)) {
        const item = row.match(/fnGoDetail\(\s*(\d+)\s*\)[^>]*>([\s\S]*?)<\/a>/);
        if (!item) continue;
        const title = item[2].replace(/<\/?(?:span|img|i|em|strong|b|br)\b[^>]*>/gi, "").replace(/\s+/g, " ").trim();
        const date = row.match(/REGIST_DT['"][^>]*>\s*(\d{4}-\d\d-\d\d)/)?.[1];
        if (!title || !date) throw Error("공고 제목 또는 등록일 누락");
        rows.push([item[1], date, title]);
    }
    if (!rows.length) throw Error("공고 없음");
    return {total: Number(info[1].replaceAll(",", "")), pages: Number(info[3]), rows};
}

async function request(board, page) {
    for (let attempt = 0; ; attempt++) {
        try {
            return await fetchPage(board, page);
        } catch (error) {
            if (attempt >= 2 || /^HTTP 4/.test(error.message)) throw error;
            await pause(3000 * (attempt + 1));
        }
    }
}

async function collect(board) {
    const cache = board === "WWW13" ? "build/ansan-index" : "build/ansan-index-" + board;
    await mkdir(cache, {recursive: true});
    const first = await request(board, 1);
    if (resume) {
        const previous = await readFile(cache + "/1.json", "utf8").catch(error => {
            if (error.code !== "ENOENT") throw error;
        });
        if (previous && previous !== JSON.stringify(first.rows)) {
            throw Error(board + " 첫 페이지 변경, 캐시 없이 다시 수집하세요.");
        }
    }
    const entries = new Map();
    const dest = directory + "/" + board + ".json";
    const previous = recent ? JSON.parse(await readFile(dest, "utf8")) : null;
    const known = recent && new Map(previous.entries.map(entry => [entry.number, entry]));
    if (recent && (previous.board !== board || previous.total !== previous.entries.length || known.size !== previous.total)) {
        throw Error(board + " 기존 목록 오류");
    }
    const refresh = process.argv.find(arg => arg.startsWith("--pages="))?.slice(8).split(",").map(Number) ?? [];
    for (let page = 1; page <= first.pages; page++) {
        const file = cache + "/" + page + ".json";
        let rows;
        if (page === 1) rows = first.rows;
        else if (resume && !refresh.includes(page)) {
            try {
                rows = JSON.parse(await readFile(file, "utf8"));
            } catch (error) {
                if (offline || error.code !== "ENOENT") throw error;
            }
        }
        if (!rows) {
            await pause(650);
            const response = await request(board, page);
            if (response.total !== first.total) throw Error(board + " 수집 중 게시물 수 변경");
            rows = response.rows;
        }
        if (!recent && (!resume || page === 1 || !offline || refresh.includes(page))) await writeFile(file, JSON.stringify(rows));
        for (const [number, date, title] of rows) {
            entries.set(number, {number, date, title});
        }
        if (recent && page < first.pages) {
            if (canReuseOlderEntries(known, entries, rows, first.total)) {
                for (const [number, entry] of known) if (!entries.has(number)) entries.set(number, entry);
                console.log(board, "최근 확인 페이지", page);
                break;
            }
            if (page >= 15) {
                console.error(board + " 기존 목록 유지, 전체 갱신 필요");
                process.exitCode = 1;
                return;
            }
        }
        if (page % 100 === 0) console.log(board, page, "/", first.pages, entries.size);
    }
    if (entries.size !== first.total) {
        throw Error(board + " 수집 수량 불일치 " + entries.size + "/" + first.total);
    }
    const lastCheck = await request(board, 1);
    if (lastCheck.total !== first.total || JSON.stringify(first.rows) !== JSON.stringify(lastCheck.rows)) {
        throw Error(board + " 수집 중 목록 변경");
    }
    const snapshot = {board, collectedAt: new Date().toISOString(), total: first.total, entries: [...entries.values()]};
    await writeFile(dest + ".tmp", JSON.stringify(snapshot));
    await rename(dest + ".tmp", dest);
    console.log(board, "저장 완료", entries.size);
}

await mkdir(directory, {recursive: true});
for (const board of boards) {
    if (process.argv.some(arg => boards.includes(arg)) && !process.argv.includes(board)) continue;
    await collect(board);
}
