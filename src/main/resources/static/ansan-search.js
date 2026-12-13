(() => {
    const element = name => document.getElementById("ansan-" + name);
    const dialog = element("search");
    const keyword = element("keyword");
    const board = element("board");
    const candidates = element("candidates");
    const count = element("count");
    const list = element("results");
    let requestId = 0;
    let page = 1;
    let currentQuery = "";
    let currentBoard = "";

    async function search(nextPage) {
        const sequence = ++requestId;
        const params = new URLSearchParams({query:currentQuery, page:nextPage});
        if (candidates.checked) params.set("candidatesOnly", "true");
        if (currentBoard) params.set("board", currentBoard);
        count.textContent = "공고를 찾고 있어요.";
        list.replaceChildren();
        element("pages").hidden = true;
        try {
            const response = await fetch("/api/v1/ansan-notices?" + params, {cache:"no-store"});
            if (!response.ok) throw new Error();
            const data = await response.json();
            if (sequence !== requestId) return;
            page = data.page;
            const pages = Math.ceil(data.total / data.size);
            count.textContent = data.total ? "검색 결과 " + data.total.toLocaleString("ko-KR") + "건"
                    : "일치하는 제목이 없어요. 검색어를 줄이거나 전체 게시판을 선택해보세요.";
            for (const notice of data.results) {
                const item = document.createElement("li");
                const meta = document.createElement("small");
                meta.textContent = notice.board + " · " + notice.date;
                const link = document.createElement("a");
                link.href = notice.url;
                link.target = "_blank";
                link.rel = "noopener noreferrer";
                link.textContent = notice.title + " ↗";
                item.append(meta, link);
                if (notice.candidate) {
                    const detail = document.createElement("details");
                    const summary = document.createElement("summary");
                    summary.textContent = "지원사업 후보 · 본문 확인 " + new Date(notice.checkedAt).toLocaleDateString("ko-KR");
                    const excerpt = document.createElement("p");
                    excerpt.style.whiteSpace = "pre-line";
                    excerpt.textContent = notice.evidence || "신청 조건은 원문과 첨부파일을 확인해주세요.";
                    detail.append(summary, excerpt);
                    item.append(detail);
                }
                list.append(item);
            }
            element("pages").hidden = pages < 2;
            element("page").textContent = page + " / " + pages;
            element("prev").disabled = page === 1;
            element("next").disabled = page >= pages;
            dialog.scrollTop = 0;
        } catch {
            if (sequence === requestId) count.textContent = "검색에 실패했어요. 다시 검색해주세요.";
        }
    }

    async function openSearch(query = "") {
        const sequence = ++requestId;
        candidates.checked = false;
        dialog.showModal();
        keyword.value = query;
        keyword.focus();
        list.replaceChildren();
        element("pages").hidden = true;
        count.textContent = "";
        board.replaceChildren(new Option("전체 게시판", ""));
        const coverage = element("coverage");
        coverage.textContent = "수집 범위를 확인하고 있어요.";
        try {
            const response = await fetch("/api/v1/ansan-notices/coverage", {cache:"no-store"});
            if (!response.ok) throw new Error();
            const sources = await response.json();
            if (sequence !== requestId) return;
            if (!sources.length) {
                coverage.textContent = "아직 수집된 목록이 없어요. 아래 안산시청 링크에서 원문을 볼 수 있어요.";
                return;
            }
            for (const source of sources) {
                board.add(new Option(source.label + " (" + source.count.toLocaleString("ko-KR") + "건)", source.board));
            }
            const total = sources.reduce((sum, source) => sum + source.count, 0);
            const latest = sources.map(source => source.latest).sort().at(-1);
            coverage.textContent = sources.length + "개 게시판 · 총 " + total.toLocaleString("ko-KR")
                + "건 · 최근 등록일 " + latest;
            currentBoard = "";
            currentQuery = query;
            await search(1);
        } catch {
            if (sequence === requestId) coverage.textContent = "수집 범위를 확인하지 못했어요. 다시 열어주세요.";
        }
    }

    document.getElementById("open-ansan").onclick = () => openSearch();
    document.addEventListener("ansan-search", event => openSearch(event.detail));
    dialog.onclose = () => { requestId++; };
    element("query").onsubmit = event => {
        event.preventDefault();
        currentQuery = keyword.value.trim();
        currentBoard = board.value;
        search(1);
    };
    candidates.onchange = () => element("query").requestSubmit();
    board.onchange = () => element("query").requestSubmit();
    element("prev").onclick = () => search(page - 1);
    element("next").onclick = () => search(page + 1);
})();
