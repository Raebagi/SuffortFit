function rentReviewPanel(notice, sessionId) {
    const panel = document.createElement("section");
    panel.setAttribute("aria-live", "polite");
    let answers = {};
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
    async function update(change) {
        Object.assign(answers, change);
        panel.replaceChildren();
        line("조건을 확인하고 있습니다.");
        try {
            const response = await fetch("/chat/" + sessionId + "/official-rent-review", jsonPost(answers));
            if (!response.ok) throw new Error();
            const result = await response.json();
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
                button("확인", () => { if (year.reportValidity()) update({birthYear:year.valueAsNumber}); });
                button("건너뛰기", () => update({skipYear:true}));
            } else if (result.next) {
                const separate = result.next === "SEPARATE";
                line(separate ? "현재 부모님과 따로 거주하나요?" : "본인이 소유한 주택이 있나요?");
                for (const [label, value] of [["예","YES"],["아니요","NO"],["잘 모르겠어요","UNKNOWN"]]) {
                    button(label, () => update({[separate ? "separateHousehold" : "ownsHome"]:value}));
                }
            } else {
                line("신청 준비 · 위의 원문 링크에서 첨부 공고문의 제출 서류와 접수 기간을 확인하세요.");
                button("다시 확인", start);
            }
        } catch {
            panel.replaceChildren();
            line("조건을 확인하지 못했습니다. 상담과 최신 공고를 확인해주세요.");
            button("다시 시도", () => update({}));
        }
    }
    function start() { answers = {}; update({}); }
    button("내 정보로 공고 조건 확인", start);
    return panel;
}
