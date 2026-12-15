let supportGuides = typeof module !== "undefined" ? require("./support-catalog.json") : [];
const catalogReady = typeof document === "undefined" ? Promise.resolve() :
    fetch("/support-catalog.json").then(response => {
        if (!response.ok) throw new Error();
        return response.json();
    }).then(guides => { supportGuides = guides; }).catch(() => { supportGuides = []; });

function appendGuideLinks(group, text) {
    catalogReady.then(() => {
        const links = document.createElement("div");
        links.className = "guide-links";
        for (const guide of supportGuides) {
            if (!text.replaceAll(" ", "").includes(guide.title.replaceAll(" ", ""))) continue;
            const link = document.createElement("a");
            link.href = guide.url;
            link.target = "_blank";
            link.rel = "noopener noreferrer";
            link.textContent = guide.title + " 공식 안내 ↗";
            links.append(link);
        }
        if (links.childElementCount) group.append(links);
    });
}


function matchGuides(profile, year) {
    const birth = profile.age?.state === "CONFIRMED" ? profile.age.birthYear : null;
    const age = Number.isInteger(birth) ? year - birth : null;
    const ansan = profile.region?.state === "CONFIRMED" && profile.region.region === "ANSAN";
    const topics = profile.interests ?? [];
    return supportGuides.flatMap(guide => {
        if (guide.gyeonggi && !ansan) return [];
        if (age !== null && (age < guide.min || age - 1 > guide.max)) return [];
        const preferred = guide.topics.some(topic => topics.includes(topic));
        const checkAge = guide.min && (age === null || age === guide.min || age - 1 === guide.max);
        const reason = [preferred && "관심 분야 일치", guide.gyeonggi && "경기도 주민등록 확인 필요",
            checkAge && "신청일 기준 만 나이 확인 필요"].filter(Boolean).join(" · ");
        return [{guide, preferred, reason}];
    }).sort((a,b) => Number(b.preferred) - Number(a.preferred));
}

function renderSupportGuides(container, profile, topic = null) {
    if (!supportGuides.length) {
        const slot = document.createElement("div");
        container.append(slot);
        catalogReady.then(() => {
            if (supportGuides.length) renderSupportGuides(slot, profile, topic);
            else slot.textContent = "지원제도 목록을 불러오지 못했어요.";
        });
        return;
    }
    const year = Number(new Intl.DateTimeFormat("en", {year:"numeric", timeZone:"Asia/Seoul"}).format(new Date()));
    const matches = matchGuides(profile, year).filter(m => !topic || m.guide.topics.includes(topic));
    const group = document.createElement("section");
    group.className = "support-guides";
    const heading = document.createElement("strong");
    heading.textContent = topic ? ({EMPLOYMENT:"취업·구직", HOUSING:"주거", EDUCATION:"교육", STARTUP:"창업"})[topic] + " 지원제도"
        : matches.some(m => m.guide.gyeonggi) ? "정부·경기도 지원제도" : "정부 지원제도";
    const note = document.createElement("p");
    note.textContent = matches.length ? "2026.12.15 기준 · 접수 여부는 기관에서 확인하세요." : "현재 확인된 정보에 맞는 정부 제도가 없어요.";
    group.append(heading, note);
    const more = document.createDocumentFragment();
    matches.forEach(({guide, reason}, index) => {
        const card = document.createElement("details");
        const title = document.createElement("summary");
        title.textContent = guide.title;
        if (topic) {
            const benefit = document.createElement("span");
            benefit.textContent = guide.benefit;
            title.append(benefit);
        }
        const description = document.createElement("p");
        description.textContent = [reason, !topic && guide.benefit].filter(Boolean).join(" · ");
        description.hidden = !description.textContent;
        const label = document.createElement("label");
        label.textContent = guide.question;
        const select = document.createElement("select");
        select.add(new Option("선택해 주세요", ""));
        select.add(new Option("네", "yes"));
        select.add(new Option("아니요", "no"));
        select.add(new Option("잘 모르겠어요", "unknown"));
        label.append(select);
        const action = document.createElement("p");
        action.setAttribute("aria-live", "polite");
        select.onchange = () => {
            action.textContent = select.value === "unknown" ? "아래 공식 안내에서 대상과 신청 절차를 먼저 확인하세요."
                : guide[select.value] || "";
        };
        const link = document.createElement("a");
        link.href = guide.url;
        link.target = "_blank";
        link.rel = "noopener noreferrer";
        link.textContent = guide.agency + " 공식 안내 ↗";
        card.append(title, description, label, action, link);
        (index < 3 ? group : more).append(card);
    });
    if (more.childElementCount) {
        const expand = document.createElement("button");
        expand.type = "button";
        expand.className = "quiet";
        expand.textContent = "다른 제도 " + more.childElementCount + "개 보기";
        expand.onclick = () => {
            const first = more.querySelector("summary");
            expand.replaceWith(more);
            first.focus({preventScroll:true});
        };
        group.append(expand);
    }
    container.append(group);
}

if (typeof module !== "undefined") module.exports = {matchGuides};
