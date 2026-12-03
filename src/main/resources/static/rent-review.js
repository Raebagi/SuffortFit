function rentReviewPanel(notice, sessionId) {
    const panel = document.createElement("section");
    panel.setAttribute("aria-live", "polite");
    let revision = 0;
    function button(label, action) {
        const item = document.createElement("button");
        item.type = "button";
        item.textContent = label;
        item.onclick = action;
        panel.append(item);
    }
    function line(value) {
        const p = document.createElement("p");
        p.textContent = value;
        panel.append(p);
    }
    async function update(field, value) {

        panel.replaceChildren();
        line("조건을 확인하고 있습니다.");
        try {
            const response = await fetch("/chat/" + sessionId + "/official-rent-review/history",
                    field ? jsonPost({revision, field, value}) : {cache:"no-store"});
            if (!response.ok) throw new Error();
            const view = await response.json();
            if (id !== sessionId || !panel.isConnected) return;
            revision = view.revision;
            view.entries.forEach(append);
            if (view.entries.length) {
                const evaluation = panel.closest("article")?.querySelector(".personal-assessment");
                if (evaluation) evaluation.textContent = [view.result.status, ...view.result.reasons].join(" · ");
                if (document.getElementById("review-history").open) loadReviewHistory();
            }
            if (revision === 0) {
                panel.replaceChildren();
                button("내 정보로 공고 조건 확인", () => update("START"));
                return;
            }
            const result = view.result;
            panel.replaceChildren();
            line(notice.status + " · " + result.status);
            result.reasons.forEach(line);
            if (result.next === "YEAR") {
                line("몇 년생인가요?");
                const year = document.createElement("input");
                year.type = "number";
                year.min = "1000";
                year.max = "9999";
                year.required = true;
                year.setAttribute("aria-label", "출생연도 네 자리");
                panel.append(year);
                button("확인", () => { if (year.reportValidity()) update("YEAR", year.value); });
                button("건너뛰기", () => update("YEAR", "SKIP"));
            } else if (result.next) {
                const separate = result.next === "SEPARATE";
                line(separate ? "현재 부모님과 따로 거주하나요?" : "본인이 소유한 주택이 있나요?");
                for (const [label, value] of [["예","YES"],["아니요","NO"],["잘 모르겠어요","UNKNOWN"]]) {
                    button(label, () => update(result.next, value));
                }
            } else {
                panel.append(preparationChecklist(notice, "ansan-rent-2026-v2"));

            }
            button("답변 처음부터 수정", () => update("START"));
        } catch {
            panel.replaceChildren();
            line("조건을 확인하지 못했습니다. 상담과 최신 공고를 확인해주세요.");
            button("다시 시도", () => update());
        }
    }
    update();
    return panel;
}

function preparationChecklist(notice, program) {
    const checklist = document.createElement("details");
    const summary = document.createElement("summary");
    summary.textContent = "신청 준비 체크리스트";
    const source = document.createElement("a");
    source.href = notice.officialUrl;
    source.textContent = "안산시 공식 안내 확인";
    source.target = "_blank";
    source.rel = "noopener noreferrer";
    const progress = document.createElement("p");
    progress.setAttribute("role", "status");
    const items = document.createElement("div");
    items.className = "check-items";
    checklist.append(summary, source, progress, items);

    bindChecklist(checklist, program);
    return checklist;
}
