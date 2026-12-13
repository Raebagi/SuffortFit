// Compare individual expressions only. Distinct clauses can describe different programs.
function compareNoticeConditions(conditions, profile, year) {
    if (!profile || !conditions?.length) return [];
    const fields = new Set(conditions.map(c => c.field));
    const notes = [];
    if (fields.has("RESIDENCE")) {
        const region = profile.region;
        if (region?.state !== "CONFIRMED") notes.push("안산 거주 여부 확인 필요");
        else if (region.region === "ANSAN") {
            const registered = conditions.some(c => c.field === "RESIDENCE" && c.expression.includes("주민등록"));
            notes.push(registered ? "거주지 일치 · 주민등록지 별도 확인" : "안산 거주 조건과 일치");
        } else notes.push("입력한 거주지가 안산시와 달라요");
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
                if (oldest < min || youngest > max) notes.push(year + "년 기준 연령 범위 밖");
                else if (youngest >= min && oldest <= max) notes.push(year + "년 기준 연령 범위 안");
                else notes.push("생일과 공고 기준일에 따라 달라져요");
            }
        }
    }
    const missing = {CHILD_MONTHS:"아동 월령", MEDIAN_INCOME:"가구 소득", HOUSING:"무주택 요건", EMPLOYMENT:"취업 상태"};
    const check = Object.keys(missing).filter(key => fields.has(key)).map(key => missing[key]);
    if (check.length) notes.push(check.join("·") + " 확인 필요");
    return notes;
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

if (typeof module !== "undefined") module.exports = {compareNoticeConditions, noticeAgeBounds};
