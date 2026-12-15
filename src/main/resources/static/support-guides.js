const supportGuides = [
    {
        title:"국민취업지원제도", agency:"고용24", topics:["EMPLOYMENT","LIVING"], min:15, max:69,
        benefit:"구직 상담과 취업 지원을 받고, 유형에 따라 수당도 확인할 수 있어요.",
        question:"현재 일자리를 구하고 있나요?",
        yes:"고용24에서 구직 등록 후 취업지원 신청으로 들어가세요. 유형별 가구 소득·재산·취업 경험을 확인하세요.",
        no:"취업 의사와 구직 활동이 필요한 제도예요. 훈련부터 알아보려면 국민내일배움카드를 확인하세요.",
        url:"https://www.work24.go.kr/ua/z/z/1300/selectEmssRqutIntro.do?intro=1"
    },
    {
        title:"국민내일배움카드", agency:"고용24", topics:["EDUCATION","EMPLOYMENT"],
        benefit:"직업훈련 과정의 수강료를 지원받을 수 있어요.",
        question:"배우고 싶은 직업훈련 과정이 있나요?",
        yes:"카드 발급 제외 대상에 해당하는지 먼저 확인하고, 원하는 과정의 자비부담액과 개강일을 비교하세요.",
        no:"고용24에서 관심 직종의 훈련 과정을 먼저 탐색해 보세요. 재학·재직 상태에 따른 발급 제한이 있어요.",
        url:"https://www.work24.go.kr/hr/h/a/1100/selectIssuGudn.do"
    },
    {
        title:"The 경기패스", agency:"경기도청", topics:["LIVING"], min:19, gyeonggi:true,
        benefit:"경기도에 주민등록을 둔 19세 이상 도민의 대중교통비 환급 제도예요.",
        question:"한 달에 대중교통을 15회 이상 이용하나요?",
        yes:"K-패스 전용 카드를 발급받고 K-패스에 가입해 카드와 주소지를 등록하세요.",
        no:"월 15회 이용 기준에 미치지 않을 수 있어요. 가입 첫 달 등 예외 적용 여부를 확인하세요.",
        url:"https://www.gg.go.kr/contents/contents.do?ciIdx=987115&menuId=266077"
    },
    {
        title:"경기도 어린이·청소년 교통비 지원", agency:"경기도청", topics:["LIVING"], min:6, max:18, gyeonggi:true,
        benefit:"경기도에 주민등록을 둔 6~18세 어린이·청소년의 교통비를 지원해요.",
        question:"본인 명의로 등록할 교통카드가 있나요?",
        yes:"공식 안내에서 거주지 인증과 교통카드 등록 방법, 지급 수단을 확인하세요.",
        no:"대리 신청도 가능해요. 보호자와 함께 등록할 수 있는 교통카드 종류를 먼저 확인하세요.",
        url:"https://www.gg.go.kr/contents/contents.do?ciIdx=987119&menuId=266082"
    },
    {
        title:"청년도전지원사업", agency:"고용24", topics:["EMPLOYMENT"], min:18, max:34,
        benefit:"구직을 다시 시작하는 청년을 위한 상담과 맞춤 프로그램이에요. 구직단념청년 유형 기준으로 안내해요.",
        question:"최근 6개월 동안 취업이나 교육·직업훈련에 참여한 적이 있나요?",
        yes:"구직단념청년 유형의 참여 이력 조건과 다를 수 있어요. 운영기관에서 다른 참여 유형도 확인하세요.",
        no:"구직단념청년 문답표 기준과 거주지 인근 운영기관의 모집 일정을 확인하세요.",
        url:"https://www.work24.go.kr/wk/g/b/1100/busiIntro.do"
    },
    {
        title:"청년전용 버팀목전세자금", agency:"주택도시기금", topics:["HOUSING"], min:19, max:34,
        benefit:"전세 보증금을 위한 대출 상품이에요. 원금과 이자를 갚아야 해요.",
        question:"세대원 전원이 무주택이고 본인이 세대주 또는 예비 세대주인가요?",
        yes:"계약 전 소득·자산, 임차 주택과 보증 요건을 확인하고 기금 수탁은행에 상담하세요.",
        no:"기본 무주택·세대주 요건과 다를 수 있어요. 예외 여부는 기금 수탁은행에서 확인하세요.",
        url:"https://nhuf.molit.go.kr/FP/FP05/FP0502/FP05020301.jsp"
    },
    {
        title:"창업에듀", agency:"K-Startup", topics:["STARTUP","EDUCATION"],
        benefit:"예비 창업자와 창업자를 위한 무료 온라인 강의예요.",
        question:"이미 사업을 시작했나요?",
        yes:"사업 운영과 성장 단계에 맞춰 필요한 실무 강의를 선택하세요.",
        no:"창업 준비 단계의 아이디어 검증과 사업계획서 강의부터 살펴보세요.",
        url:"https://www.k-startup.go.kr/edu/home/main/index"
    }
];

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
