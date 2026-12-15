// Compare individual expressions only. Distinct clauses can describe different programs.
function compareNoticeConditions(conditions, profile, year) {
    return assessNotice(conditions, profile, year).notes;
}

function assessNotice(conditions, profile, year) {
    if (!profile || !conditions?.length) return {notes:[], priority:0, label:"원문 확인"};
    let matches = 0;
    let conflict = false;
    const fields = new Set(conditions.map(c => c.field));
    const notes = [];
    if (fields.has("RESIDENCE")) {
        const region = profile.region;
        if (region?.state !== "CONFIRMED") notes.push("안산 거주 여부 확인 필요");
        else if (region.region === "ANSAN") {
            const registered = conditions.some(c => c.field === "RESIDENCE" && c.expression.includes("주민등록"));
            if (!registered) matches++;
            notes.push(registered ? "거주지 일치 · 주민등록지 별도 확인" : "안산 거주 조건과 일치");
        } else {
            conflict = !conditions.some(c => c.field === "RESIDENCE" && /또는|생활권|재학|예외/.test(c.evidence));
            notes.push("입력한 거주지가 안산시와 달라요");
        }
    }
    if (fields.has("AGE")) {
        const age = profile.age;
        const ages = conditions.filter(c => c.field === "AGE");
        if (age?.state !== "CONFIRMED" || !Number.isInteger(age.birthYear)) {
            notes.push("출생연도 확인 필요");
        } else if (ages.length > 1 || /또는|일부|예외/.test(ages[0].evidence)) {
            notes.push("연령 기준이 여러 가지예요. 해당 유형을 확인하세요");
        } else {
            const bounds = noticeAgeBounds(ages[0].expression);
            if (!bounds) notes.push("원문에서 연령 기준 확인 필요");
            else {
                const [min, max] = bounds;
                const oldest = year - age.birthYear;
                const youngest = Math.max(0, oldest - 1);
                if (oldest < min || youngest > max) {
                    conflict = true;
                    notes.push(year + "년 기준 연령 범위 밖");
                } else if (youngest >= min && oldest <= max) {
                    matches++;
                    notes.push(year + "년 기준 연령 범위 안");
                } else notes.push("생일과 공고 기준일에 따라 달라져요");
            }
        }
    }
    const missing = {CHILD_MONTHS:"아동 월령", MEDIAN_INCOME:"가구 소득", HOUSEHOLD_SIZE:"가구원 수", HOUSING:"무주택 요건", EMPLOYMENT:"취업 상태"};
    const check = Object.keys(missing).filter(key => fields.has(key)).map(key => missing[key]);
    if (check.length) notes.push(check.join("·") + " 확인 필요");
    if (conflict) return {notes, priority:-1, label:"입력 정보와 차이 있음"};
    if (matches) return {notes, priority:matches + 1, label:"일치하는 조건 있음"};
    return {notes, priority:1, label:"추가 확인"};
}

// Only downgrade explicit dated ranges. The excerpt may cover just one round.
function excerptPeriod(evidence, today) {
    if (!evidence || !today) return null;
    const lines = evidence.split(/\r?\n/).filter(line => /(?:신청|접수|모집)\s*기간/.test(line));
    if (lines.length === 2 && lines.every(line => line.startsWith("[PDF] ")) &&
            lines.some(line => line.startsWith("[PDF] 미달 및 대기 접수기간"))) {
        const regular = excerptPeriod(lines.find(line => !line.includes("미달 및 대기")), today);
        const waiting = excerptPeriod(lines.find(line => line.includes("미달 및 대기")), today);
        if (!regular || !waiting || waiting.start <= regular.end) return null;
        return today > regular.end ? {...waiting, waiting:true} : regular;
    }
    if (lines.length !== 1 || /연장|변경|수시|상시|매월|추가접수|…/.test(lines[0])) return false;
    const line = lines[0].replace(/\s+\d{1,2}:\d{2}\s*[~∼～]\s*\d{1,2}:\d{2}\s*$/, "")
        .replace(/\s+\d{1,2}:\d{2}/g, "").replace(/\([월화수목금토일]\)|\s/g, "");
    if ((line.match(/[~∼～]/g) || []).length !== 1) return false;
    const dates = line.match(/기간:?(?:\[\d순위\])?(20\d{2})\.(\d{1,2})\.(\d{1,2})\.?[~∼～](?:(20\d{2})\.)?(\d{1,2})\.(\d{1,2})(?!\d)/);
    if (!dates) return false;
    function day(year, month, date) {
        const stamp = new Date(Date.UTC(+year, +month - 1, +date));
        if (stamp.getUTCFullYear() !== +year || stamp.getUTCMonth() !== +month - 1 || stamp.getUTCDate() !== +date) return null;
        return stamp.toISOString().slice(0, 10);
    }
    const start = day(dates[1], dates[2], dates[3]);
    const end = day(dates[4] || dates[1], dates[5], dates[6]);
    return start && end && start <= end ? {start, end} : null;
}

const interestTopics = {
    EMPLOYMENT: ["취업", /취업|구직|일자리|면접|행정체험연수|직업훈련|응시료/],
    HOUSING: ["주거", /월세|전세|주택|입주자|주거비/],
    EDUCATION: ["교육", /교육|수강|강좌|장학|학자금|등록금|부트캠프/],
    LIVING: ["생활", /생활비|돌봄|양육|의료비|생계비/],
    STARTUP: ["창업", /창업|사업화/]
};

function suggestInterest(text) {
    if (!text || /친구|자녀|동생|부모|배우자|남편|아내|아니|않|말고|안\s*해|그만|포기|없어/.test(text)) return null;
    const cues = [
        ["EMPLOYMENT", /취업\s*준비|취준|구직\s*중|일자리(?:를)?\s*찾|면접\s*준비/],
        ["HOUSING", /월세(?:를)?\s*내|전세(?:로)?\s*살|주거비(?:가)?\s*부담/],
        ["EDUCATION", /장학금(?:을)?\s*찾|학자금(?:이)?\s*필요/],
        ["LIVING", /생활비(?:가)?\s*부담|돌봄\s*지원(?:이)?\s*필요/],
        ["STARTUP", /창업\s*준비|창업(?:을)?\s*계획/]
    ];
    const found = cues.filter(([, pattern]) => pattern.test(text));
    return found.length === 1 ? found[0][0] : null;
}

// Stable sorting keeps the official publication order when priorities tie.
function reviewChanges(entries) {
    // The API returns newest first. Compare adjacent evaluations of the same program.
    const previous = new Map();
    const changes = new Map();
    for (const entry of [...entries].reverse()) {
        const key = entry.programId || entry.noticeVersion;
        const older = previous.get(key);
        previous.set(key, entry);
        if (!older) continue;
        const notes = [];
        if (older.noticeVersion !== entry.noticeVersion) notes.push("공고 버전 변경");
        if (older.status !== entry.status) notes.push(older.status + " → " + entry.status);
        else if (older.reasons.join("\n") !== entry.reasons.join("\n")) notes.push("판단 근거 변경");
        if (notes.length) changes.set(entry, notes.join(" · "));
    }
    return changes;
}

function candidateScope(notice, answers) {
    if (!notice.candidate || !notice.conditions?.some(condition => condition.field !== "AGE")) return "";
    const answer = answers.get(notice.url);
    if (!answer || answer.revision !== notice.checkedAt) return "new";
    return answer.pending ? "pending" : "done";
}

function filterCandidates(rows, scope, answers) {
    if (!scope) return rows;
    if (scope === "documents") return rows.filter(row => row.documents?.length);
    return rows.filter(row => {
        const state = candidateScope(row, answers);
        return scope === "guided" ? Boolean(state) : state === scope;
    });
}

function orderCandidates(notices, profile, year, today, answers) {
    return notices.map(notice => {
        const fit = assessCandidate(notice, profile, year, answers);
        const period = excerptPeriod(notice.evidence, today);
        if (period && period.end < today) {
            fit.priority = -2;
            fit.label = "발췌 기간 지남";
        } else if (period && fit.priority > 0) {
            const kind = period.waiting ? "미달·대기 접수" : "접수";
            if (period.start <= today) {
                fit.notes.unshift(kind + " " + period.end + "까지 · 마감 시각 확인 필요");
                fit.inPeriod = !period.waiting;
            } else {
                fit.notes.unshift(kind + " " + period.start + "부터");
            }
        }
        const topic = profile?.interests?.find(key => interestTopics[key]?.[1].test(notice.title));
        if (topic && fit.priority > 0) {
            fit.notes.unshift("관심 분야 · " + interestTopics[topic][0]);
            fit.preferred = true;
        }
        return {notice, fit};
    })
        .sort((a, b) => Number(!!b.fit.preferred) - Number(!!a.fit.preferred) || b.fit.priority - a.fit.priority
                || Number(!!b.fit.inPeriod) - Number(!!a.fit.inPeriod))
        .map(({notice, fit}) => ({...notice, fit}));
}

function assessCandidate(notice, profile, year, answers) {
    const state = answers?.get(notice.url);
    if (!state || !notice.checkedAt || state.revision !== notice.checkedAt || !notice.conditions?.length) {
        return assessNotice(notice.conditions, profile, year);
    }
    const labels = {CHILD_MONTHS:"아동 월령", MEDIAN_INCOME:"가구 소득", HOUSING:"무주택 요건",
        EMPLOYMENT:"취업 상태", RESIDENCE:"거주 요건", HOUSEHOLD_SIZE:"가구원 수"};
    const resolved = new Set();
    const notes = [];
    let conflict = false;
    for (const [field, label] of Object.entries(labels)) {
        const value = state.answers[field];
        const terms = notice.conditions.filter(c => c.field === field);
        if (!terms.length || !value) continue;
        // Separate thresholds may describe alternatives, not cumulative requirements.
        if (new Set(terms.map(c => c.expression)).size > 1 || terms.some(c => /또는|일부|예외/.test(c.evidence))) continue;
        if (value !== "일치" && value !== "불일치") continue;
        if (field === "RESIDENCE" && !terms[0].expression.includes("주민등록") && profile?.region?.state === "CONFIRMED") continue;
        resolved.add(field);
        notes.push(label + " " + value + " (내 답변)");
        if (value === "불일치") conflict = true;
    }
    const remaining = notice.conditions.filter(c => !resolved.has(c.field));
    const base = assessNotice(remaining, profile, year);
    if (!resolved.size) return base;
    notes.push(...base.notes);
    if (conflict || base.priority < 0) return {notes, priority:-1, label:"입력 정보와 차이 있음"};
    return {notes, priority:Math.max(base.priority, 1) + resolved.size, label:"답변 반영 · 일치하는 조건 있음"};
}

function noticeAgeBounds(expression) {
    const text = expression.replace(/\s/g, "").replace(/만(?=\d)/g, "");
    const pair = text.match(/^(\d+)세?(이상|초과)?[~～˜∼–-]?(\d+)세(미만|이하)?$/);
    if (pair && /[~～˜∼–-]|이상|초과/.test(text)) {
        const min = Number(pair[1]) + Number(pair[2] === "초과");
        const max = Number(pair[3]) - Number(pair[4] === "미만");
        return min <= max ? [min, max] : null;
    }
    const single = text.match(/^(\d+)세(이상|초과|이하|미만)$/);
    if (!single) return null;
    const age = Number(single[1]);
    return {이상:[age, Infinity], 초과:[age + 1, Infinity], 이하:[0, age], 미만:[0, age - 1]}[single[2]];
}

function noticeTiming(notice, now = new Date()) {
    const unknown = {label:"", soon:false};
    const open = notice.recruitmentStatus === "OPEN";
    const upcoming = notice.recruitmentStatus === "UPCOMING";
    const target = open ? notice.end : notice.start;
    if ((!open && !upcoming) || !target) return unknown;
    const today = new Intl.DateTimeFormat("sv-SE", {timeZone:"Asia/Seoul"}).format(now);
    const days = (Date.parse(target) - Date.parse(today)) / 86400000;
    if (!Number.isInteger(days) || days < 0) return unknown;
    if (open) return {label:days === 0 ? "오늘 마감" : "마감 D-" + days, soon:days <= 7};
    return {label:days === 0 ? "오늘 접수 시작" : "접수 시작 D-" + days, soon:false};
}

function calendarDate(notice, now = new Date()) {
    if (!["OPEN", "UPCOMING"].includes(notice.recruitmentStatus)) return null;
    if (notice.periodCheckResult && notice.periodCheckResult !== "MATCHED") return null;
    if (!notice.start || !notice.end || notice.start > notice.end) return null;
    const today = new Intl.DateTimeFormat("sv-SE", {timeZone:"Asia/Seoul"}).format(now);
    return notice.end >= today ? notice.end : null;
}

function calendarText(value) {
    return value.replace(/\\/g, "\\\\").replace(/\r\n?|\n/g, "\\n").replace(/[,;]/g, "\\$&");
}

function foldCalendarLine(line) {
    const encoder = new TextEncoder();
    let result = "";
    let bytes = 0;
    for (const character of line) {
        const size = encoder.encode(character).length;
        if (bytes + size > 75) {
            result += "\r\n ";
            bytes = 1;
        }
        result += character;
        bytes += size;
    }
    return result;
}

function noticeCalendar(notice, date, now = new Date()) {
    const day = new Date(date + "T00:00:00Z");
    const today = new Intl.DateTimeFormat("sv-SE", {timeZone:"Asia/Seoul"}).format(now);
    if (!Number.isFinite(day.getTime()) || day.toISOString().slice(0, 10) !== date || date < today) return null;
    const deadline = calendarDate(notice, now) === date;
    const action = deadline ? "신청 마감" : "공고 확인";
    const note = deadline ? "마감 시각과 변경 사항을 공식 원문에서 확인하세요." : "직접 지정한 확인 일정입니다. 신청 기간은 공식 원문에서 확인하세요.";
    const stamp = now.toISOString().slice(0, 19).replace(/[-:]/g, "") + "Z";
    const start = date.replaceAll("-", "");
    day.setUTCDate(day.getUTCDate() + 1);
    const end = day.toISOString().slice(0, 10).replaceAll("-", "");
    return [
        "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//SupportFit//Notice Calendar//KO",
        "BEGIN:VEVENT", "UID:" + notice.versionId + "-" + start + "@supportfit.local",
        "DTSTAMP:" + stamp, "DTSTART;VALUE=DATE:" + start, "DTEND;VALUE=DATE:" + end,
        "SUMMARY:" + calendarText("[" + action + "] " + notice.title),
        "DESCRIPTION:" + calendarText([notice.agency, note, notice.officialUrl].join("\n")),
        "TRANSP:TRANSPARENT", "END:VEVENT", "END:VCALENDAR", ""
    ].map(foldCalendarLine).join("\r\n");
}

function preparationSummary(notices) {
    const active = notices.filter(item => item.status === "PREPARING" && item.current);
    const submitted = notices.filter(item => item.status === "SUBMITTED_BY_USER").length;
    let documents = 0;
    let steps = 0;
    let unlisted = 0;
    for (const item of active) {
        documents += Math.max(0, item.total - item.prepared);
        steps += Math.max(0, item.totalSteps - item.completedSteps);
        if (!item.total && !item.totalSteps) unlisted++;
    }
    const lines = ["현재 공고 준비 중 " + active.length + "건 · 제출 기록 " + submitted + "건"];
    if (active.length > unlisted) lines.push("남은 서류 " + documents + "개 · 남은 신청 단계 " + steps + "개");
    if (unlisted) lines.push("등록된 서류·단계가 없는 " + unlisted + "건은 원문을 확인하세요.");
    return lines.join("\n");
}

function preparationText(notice, documents, steps, checklist, onlyRemaining) {
    const lines = [notice.title, notice.officialUrl, onlyRemaining ? "미완료 항목" : "신청 준비 목록"];
    if (!notice.current) lines.push("이전 공고입니다. 최신 공고를 확인하세요.");
    function section(title, items) {
        if (!items.length) return;
        lines.push("", title);
        const visible = items.filter(item => !onlyRemaining || !item.prepared);
        if (!visible.length) lines.push("모두 완료");
        for (const item of visible) {
            lines.push((item.prepared ? "[완료] " : "[ ] ") + item.name);
            if (item.description) lines.push("  " + item.description);
        }
    }
    section("준비 서류", documents);
    section("신청 단계", steps.map((step, index) => ({...step, name:(index + 1) + ". " + step.name})));
    section("확인 사항", checklist.map(step => ({name:step.label, prepared:step.done})));
    if (!documents.length) lines.push("", "제출 서류는 공고 원문에서 확인하세요.");
    return lines.join("\r\n");
}

if (typeof module !== "undefined") module.exports = {reviewChanges, candidateScope, filterCandidates, suggestInterest, assessCandidate, orderCandidates, assessNotice, preparationText, preparationSummary, compareNoticeConditions, noticeAgeBounds, noticeTiming, calendarDate, noticeCalendar};
