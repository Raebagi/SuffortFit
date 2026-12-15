import {mkdir, readFile, rename, writeFile} from "node:fs/promises";
import {setTimeout as pause} from "node:timers/promises";
import {existsSync} from "node:fs";

const root = ".supportfit/ansan";
const since = process.argv.slice(2).find(arg => arg !== "--missing-only") ?? "2026-09-01";
if (!/^\d{4}-\d{2}-\d{2}$/.test(since)) throw Error("YYYY-MM-DD 형식으로 입력하세요.");
const missingOnly = process.argv.includes("--missing-only");
const include = /지원|장학|바우처|입주자|수당|급여|감면|융자|일자리|청년|돌봄|대여|임대주택|참여자|교육생|훈련생|수강생|보조금|등록금|교육이용권|기회소득|취업교육|직업훈련|부트캠프|의료비|교통비|월세|생계비|임대료/;
const exclude = /합격자|채용|임용|결과공고|위원모집|압류|공시송달|행정처분|입찰|선정결과/;
await mkdir(root + "/body", {recursive:true});
let saved = 0, failed = 0;
for (const board of ["B0214", "WWW13", "B0231", "B0517"]) {
    const snapshot = JSON.parse(await readFile(root + "/" + board + ".json", "utf8"));
    for (const {date, number, title} of snapshot.entries) {
        const compact = title.replace(/\s+/g, "");
        if (date < since || !include.test(compact) || exclude.test(compact)) continue;
        if (!/^\d{1,12}$/.test(number)) throw Error("잘못된 글 번호");
        const file = root + "/body/" + board + "-" + number + ".json";
        if (missingOnly && existsSync(file)) continue;
        const url = "https://www.ansan.go.kr/www/common/bbs/selectBbsDetail.do?bbs_code=" + board + "&bbs_seq=" + number;
        try {
            const response = await fetch(url, {redirect:"error", signal:AbortSignal.timeout(20000),
                headers:{"User-Agent":"SupportFit/0.1"}});
            if ([401, 403, 429].includes(response.status)) throw Error("STOP " + response.status);
            if (!response.ok) throw Error("HTTP " + response.status);
            const html = await response.text();
            const table = [...html.matchAll(/<table\b[^>]*>[\s\S]*?<\/table>/gi)]
                .find(([value]) => />\s*내용\s*<\/th>/.test(value) && />\s*제목\s*<\/th>/.test(value));
            if (!table) throw Error("상세 표 없음");
            const data = {board, number, checkedAt:new Date().toISOString(), html:table[0]};
            await writeFile(file + ".tmp", JSON.stringify(data));
            await rename(file + ".tmp", file);
            if (++saved % 25 === 0) console.log("저장", saved);
        } catch (error) {
            if (error.message.startsWith("STOP") || error.code) throw error;
            console.warn(board, number, error.message);
            failed++;
            if (!saved && failed >= 3) throw error;
        }
        await pause(800);
    }
}
console.log({saved, failed});
if (failed) process.exitCode = 1;
