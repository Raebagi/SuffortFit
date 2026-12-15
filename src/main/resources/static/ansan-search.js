(() => {
    const element = name => document.getElementById("ansan-" + name);
    const dialog = element("search");
    const keyword = element("keyword");
    const board = element("board");
    const candidates = element("candidates");
    const order = element("order");
    const scope = element("scope");
    const count = element("count");
    const list = element("results");
    let requestId = 0;
    let page = 1;
    let ranked = null;
    let currentQuery = "";
    let currentBoard = "";

    function showConditions(detail, conditions) {
        if (!conditions?.length) return;
        const labels = {
            AGE: "연령", CHILD_MONTHS: "아동 월령", MEDIAN_INCOME: "가구 소득", HOUSEHOLD_SIZE: "가구원 수",
            RESIDENCE: "거주지", HOUSING: "주택", EMPLOYMENT: "취업 상태"
        };
        const heading = document.createElement("strong");
        heading.textContent = "본문에서 찾은 조건";
        const note = document.createElement("p");
        note.textContent = "사업 유형별로 조건이 다를 수 있어요. 기준일과 예외는 원문을 확인해주세요.";
        detail.append(heading, note);
        const groups = new Map();
        for (const condition of conditions) {
            if (!groups.has(condition.evidence)) groups.set(condition.evidence, []);
            groups.get(condition.evidence).push(labels[condition.field] + " · " + condition.expression);
        }
        for (const [evidence, terms] of groups) {
            const group = document.createElement("div");
            group.className = "ansan-conditions";
            const title = document.createElement("strong");
            title.textContent = [...new Set(terms)].join(" / ");
            const quote = document.createElement("p");
            quote.textContent = evidence;
            group.append(title, quote);
            detail.append(group);
        }
    }

    function renderComparison(item, notice) {
        const year = Number(new Intl.DateTimeFormat("en", {year:"numeric", timeZone:"Asia/Seoul"}).format(new Date()));
        const notes = notice.fit?.notes ?? assessCandidate(notice, comparisonProfile, year, candidateAnswers).notes;
        if (!notes.length) return;
        const summary = document.createElement("p");
        summary.className = "fit-summary";
        summary.textContent = notes.join(" · ");
        item.append(summary);
    }

    async function fetchPage(params, number) {
        params.set("page", number);
        const response = await fetch("/api/v1/ansan-notices?" + params, {cache:"no-store"});
        if (!response.ok) throw new Error();
        return response.json();
    }

    async function rankedResults(params, current, profile = comparisonProfile, filter = "", sortByFit = true) {
        const first = await fetchPage(params, 1);
        if (!current()) return;
        const rows = [...first.results];
        for (let n = 2; n <= Math.ceil(first.total / first.size); n++) {
            const more = await fetchPage(params, n);
            if (!current()) return;
            if (more.total !== first.total) throw new Error();
            rows.push(...more.results);
        }
        if (new Set(rows.map(item => item.url)).size !== first.total) throw new Error();
        const year = Number(new Intl.DateTimeFormat("en", {year:"numeric", timeZone:"Asia/Seoul"}).format(new Date()));
        const today = new Intl.DateTimeFormat("sv-SE", {timeZone:"Asia/Seoul"}).format(new Date());
        const filtered = filterCandidates(rows, filter, candidateAnswers);
        return {...first, total:filtered.length,
            results:sortByFit ? orderCandidates(filtered, profile, year, today, candidateAnswers) : filtered};
    }

    function startConsultation(notice) {
        if (sending) return;
        if (dialog.open) dialog.close();
        sendMessage("[" + notice.title + "] 내 조건 확인해줘", null, true);
    }

    document.addEventListener("chat-candidates", async () => {
        const panel = document.getElementById("chat-candidates");
        if (!panel || !comparisonProfile) return;
        const topic = panel.dataset.topic;
        const profile = topic ? {...comparisonProfile, interests:[topic]} : comparisonProfile;
        panel.replaceChildren();
        if (topic) renderSupportGuides(panel, profile, topic);
        const local = document.createElement("div");
        panel.append(local);
        local.textContent = "안산시 공고를 비교하고 있어요.";
        try {
            const data = await rankedResults(new URLSearchParams({candidatesOnly:"true"}), () => panel.isConnected, profile);
            if (!data || !panel.isConnected) return;
            const picks = data.results.filter(n => (!topic || n.fit.preferred) && n.fit.priority > 0 && n.conditions.some(c => c.field !== "AGE")).slice(0, 3);
            local.textContent = picks.length ? "안산시 공고 · 접수 여부와 세부 조건은 원문에서 확인해주세요." : topic ? "" : "현재 안산시 후보가 없어 다른 지원제도를 찾아봤어요.";
            if (!topic && picks.length && profile.interests?.length && !picks.some(n => n.fit.preferred)) {
                local.textContent = "안산시 공고는 다른 분야도 함께 보여드려요.";
            }
            for (const notice of picks) {
                const button = document.createElement("button");
                button.type = "button";
                button.className = "quiet";
                button.textContent = notice.title;
                button.onclick = () => startConsultation(notice);
                local.append(button);
                renderComparison(local, notice);
            }
        } catch {
            local.textContent = "안산시 공고를 불러오지 못했어요. 아래에서 다시 조회해주세요.";
        }
        if (!panel.isConnected) return;
        if (!topic) renderSupportGuides(panel, comparisonProfile);
        const all = document.createElement("button");
        all.type = "button";
        all.textContent = "안산시 공고 전체 비교";
        all.onclick = () => openSearch("", true);
        panel.append(all);
        panel.scrollIntoView({block:"nearest"});
    });

    // Rank before pagination. Never present a partially sorted page as a global ranking.
    async function results(params, nextPage, sequence) {
        const personalized = candidates.checked && (candidateAnswers.size > 0 || comparisonProfile?.region?.state === "CONFIRMED"
            || (comparisonProfile?.age?.state === "CONFIRMED" && Number.isInteger(comparisonProfile.age.birthYear)));
        element("order-label").hidden = !personalized;
        const sortByFit = personalized && order.value === "fit";
        if (!sortByFit && !scope.value) return fetchPage(params, nextPage);
        if (!ranked) {
            const data = await rankedResults(params, () => sequence === requestId, comparisonProfile, scope.value, sortByFit);
            if (!data || sequence !== requestId) return;
            ranked = data;
        }
        const start = (nextPage - 1) * ranked.size;
        return {...ranked, page:nextPage, results:ranked.results.slice(start, start + ranked.size)};
    }

    async function search(nextPage) {
        const sequence = ++requestId;
        const params = new URLSearchParams({query:currentQuery, page:nextPage});
        if (candidates.checked) params.set("candidatesOnly", "true");
        if (currentBoard) params.set("board", currentBoard);
        count.textContent = "공고를 찾고 있어요.";
        list.replaceChildren();
        element("pages").hidden = true;
        try {
            const data = await results(params, nextPage, sequence);
            if (sequence !== requestId) return;
            page = data.page;
            const pages = Math.ceil(data.total / data.size);
            count.textContent = data.total ? "검색 결과 " + data.total.toLocaleString("ko-KR") + "건"
                    : scope.value ? "조건에 맞는 공고가 없어요. 공고 유형을 전체로 바꾸거나 검색어를 줄여보세요."
                    : "일치하는 제목이 없어요. 검색어를 줄이거나 전체 게시판을 선택해보세요.";
            for (const notice of data.results) {
                const item = document.createElement("li");
                const meta = document.createElement("small");
                meta.textContent = (notice.fit ? notice.fit.label + " · " : "") + notice.board + " · " + notice.date;
                const link = document.createElement("a");
                link.href = notice.url;
                link.target = "_blank";
                link.rel = "noopener noreferrer";
                link.textContent = notice.title + " ↗";
                item.append(meta, link);
                if (notice.candidate) {
                    renderComparison(item, notice);
                    const detail = document.createElement("details");
                    const summary = document.createElement("summary");
                    summary.textContent = "지원사업 후보 · 본문 확인 " + new Date(notice.checkedAt).toLocaleDateString("ko-KR");
                    const excerpt = document.createElement("p");
                    excerpt.style.whiteSpace = "pre-line";
                    excerpt.textContent = notice.evidence || "신청 조건은 원문과 첨부파일을 확인해주세요.";
                    detail.append(summary);
                    showConditions(detail, notice.conditions);
                    const quotes = new Set((notice.conditions || []).map(c => c.evidence));
                    if (notice.evidence) {
                        excerpt.textContent = notice.evidence.split("\n")
                            .filter(line => !quotes.has(line.replace(/^[○●□▢❍]\s*/, "").replace(/\s+/g, " "))).join("\n");
                    }
                    if (excerpt.textContent && (notice.evidence || !quotes.size)) detail.append(excerpt);
                    item.append(detail);
                    if (notice.documents?.length) item.append(candidateChecklist(notice.url, notice.checkedAt, notice.documents));
                    const state = candidateScope(notice, candidateAnswers);
                    if (comparisonProfile && state) {
                        const ask = document.createElement("button");
                        ask.type = "button";
                        ask.className = "quiet";
                        ask.textContent = {new:"대화로 조건 확인", pending:"이어서 확인", done:"답변 다시 보기"}[state];
                        ask.onclick = () => startConsultation(notice);
                        item.append(ask);
                    }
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

    async function openSearch(query = "", compare = false) {
        const sequence = ++requestId;
        candidates.checked = compare;
        scope.value = "";
        for (const option of scope.options) {
            option.hidden = !comparisonProfile && ["new", "pending", "done"].includes(option.value);
        }
        ranked = null;
        order.value = "fit";
        const context = element("context");
        const facts = [];
        if (comparisonProfile?.region?.state === "CONFIRMED") facts.push(comparisonProfile.region.region === "ANSAN" ? "안산시" : "안산 외 지역");
        const age = comparisonProfile?.age;
        if (age?.state === "CONFIRMED" && Number.isInteger(age.birthYear)) facts.push(age.birthYear + "년생");
        context.textContent = facts.length
            ? facts.join(" · ") + " 기준으로 일부 조건을 비교해요. 최종 자격은 원문을 확인하세요."
            : "지원사업 후보는 본문에서 자동 분류했어요.";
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

    document.getElementById("compare-ansan").onclick = () => openSearch("", true);
    document.getElementById("open-ansan").onclick = () => openSearch();
    document.addEventListener("ansan-search", event => openSearch(event.detail));
    dialog.onclose = () => { requestId++; ranked = null; list.replaceChildren(); };
    element("query").onsubmit = event => {
        event.preventDefault();
        ranked = null;
        currentQuery = keyword.value.trim();
        currentBoard = board.value;
        search(1);
    };
    order.onchange = () => element("query").requestSubmit();
    candidates.onchange = () => {
        if (!candidates.checked) scope.value = "";
        element("query").requestSubmit();
    };
    scope.onchange = () => {
        if (scope.value) candidates.checked = true;
        element("query").requestSubmit();
    };
    board.onchange = () => element("query").requestSubmit();
    element("prev").onclick = () => search(page - 1);
    element("next").onclick = () => search(page + 1);
})();
