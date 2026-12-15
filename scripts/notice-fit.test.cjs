const test = require("node:test");
const assert = require("node:assert/strict");
const {compareNoticeConditions: compare, noticeAgeBounds: bounds} = require("../src/main/resources/static/notice-fit.js");

const profile = {age:{state:"CONFIRMED", birthYear:2001}, region:{state:"CONFIRMED", region:"ANSAN"}};
const age = expression => ({field:"AGE", expression, evidence:expression});

test("나이 범위와 경계", () => {
    assert.deepEqual(bounds("만 18세 이상 ~ 만 40세 미만"), [18, 39]);
    assert.deepEqual(bounds("19세 이상 34세 이하"), [19, 34]);
    assert.deepEqual(bounds("19~39세"), [19, 39]);
    assert.deepEqual(bounds("만 40세 미만"), [0, 39]);
    assert.equal(bounds("24개월 ~ 47개월 아동"), null);
    assert.match(compare([age("만 25세 이상")], profile, 2026)[0], /생일/);
    assert.match(compare([age("65세 이상")], profile, 2026)[0], /범위 밖/);
    assert.match(compare([age("19~39세")], profile, 2026)[0], /범위 안/);
});
test("대안 조건과 미확인 정보로 자격을 단정하지 않음", () => {
    assert.match(compare([age("65세 이상"), age("60세 이상")], profile, 2026)[0], /유형/);
    assert.match(compare([age("65세 이상")], {age:{state:"PROPOSED", birthYear:2001}}, 2026)[0], /확인 필요/);
    assert.match(compare([{field:"RESIDENCE", expression:"안산시에 주민등록"}], profile, 2026)[0], /별도 확인/);
    assert.match(compare([{field:"CHILD_MONTHS"},{field:"MEDIAN_INCOME"}], profile, 2026)[0], /아동 월령·가구 소득/);
    assert.deepEqual(compare([age("19~39세")], null, 2026), []);
});

test("한국 날짜 기준 마감일과 접수 시작일을 구분한다", () => {
    const {noticeTiming} = require("../src/main/resources/static/notice-fit.js");
    const now = new Date("2026-12-12T15:00:00Z");
    const notice = {recruitmentStatus:"OPEN", end:"2026-12-13"};
    assert.equal(noticeTiming(notice, now).label, "오늘 마감");
    assert.equal(noticeTiming({...notice, end:"2026-12-20"}, now).label, "마감 D-7");
    assert.equal(noticeTiming({recruitmentStatus:"UPCOMING", start:"2026-12-14"}, now).label, "접수 시작 D-1");
    assert.equal(noticeTiming({...notice, end:"2026-12-20"}, now).soon, true);
    assert.equal(noticeTiming({...notice, end:"2026-12-21"}, now).soon, false);
    for (const recruitmentStatus of ["CLOSED", "UNKNOWN"]) {
        assert.equal(noticeTiming({...notice, recruitmentStatus}, now).label, "");
    }
});
test("달력 파일은 한국 날짜와 한글 줄 길이를 지키고 사용자 지정 일정을 마감과 구분한다", () => {
    const {calendarDate, noticeCalendar} = require("../src/main/resources/static/notice-fit.js");
    const now = new Date("2026-12-30T15:00:00Z");
    const notice = {versionId:"abc", title:"청년, 지원;".repeat(12), agency:"안산시",
        officialUrl:"https://example.org/notice", recruitmentStatus:"OPEN", start:"2026-12-01", end:"2026-12-31"};
    assert.equal(calendarDate(notice, now), notice.end);
    const data = noticeCalendar(notice, notice.end, now);
    assert.match(data, /DTSTART;VALUE=DATE:20261231\r\nDTEND;VALUE=DATE:20270101/);
    assert.ok(data.replaceAll("\r\n ", "").includes("[신청 마감] 청년\\, 지원\\;"));
    assert.ok(data.split("\r\n").every(line => Buffer.byteLength(line) <= 75));
    const changed = {...notice, periodCheckResult:"CHANGED"};
    assert.equal(calendarDate(changed, now), null);
    assert.ok(noticeCalendar(changed, notice.end, now).includes("[공고 확인]"));
    assert.equal(noticeCalendar(notice, "2026-12-30", now), null);
    assert.equal(noticeCalendar(notice, "2027-02-29", now), null);
});
test("진행 요약은 현재 준비 중인 공고만 합산한다", () => {
    const {preparationSummary} = require("../src/main/resources/static/notice-fit.js");
    const active = {current:true, status:"PREPARING", total:4, prepared:1, totalSteps:3, completedSteps:2};
    const result = preparationSummary([active, {...active, current:false}, {...active, status:"CANCELLED"},
        {...active, status:"SUBMITTED_BY_USER"}, {...active, total:0, totalSteps:0, prepared:0, completedSteps:0}]);
    assert.ok(result.includes("준비 중 2건 · 제출 기록 1건"));
    assert.ok(result.includes("남은 서류 3개 · 남은 신청 단계 1개"));
    assert.ok(result.includes("없는 1건"));
});
test("준비 목록 저장 시 미완료 필터와 원래 단계 번호를 유지한다", () => {
    const {preparationText} = require("../src/main/resources/static/notice-fit.js");
    const notice = {title:"면접 지원", officialUrl:"https://example.org/a", current:true};
    const docs = [{name:"신청서", prepared:true}];
    const steps = [{name:"가입", prepared:true}, {name:"접수", prepared:false, description:"방문 가능"}];
    const checks = [{label:"면접일 확인", done:false}];
    const remaining = preparationText(notice, docs, steps, checks, true);
    assert.ok(remaining.includes("[ ] 2. 접수") && remaining.includes("방문 가능"));
    assert.ok(remaining.includes("면접일 확인") && remaining.includes(notice.officialUrl));
    assert.ok(!remaining.includes("가입") && !remaining.includes("신청서"));
    assert.ok(preparationText(notice, docs, steps, checks, false).includes("[완료] 신청서"));
    assert.ok(preparationText({...notice, current:false}, [], [], [], true).includes("이전 공고"));
});
test("상담 유형별로 공고를 구분하고 변경된 공고는 다시 확인한다", () => {
    const {filterCandidates} = require("../src/main/resources/static/notice-fit.js");
    const rows = ["a","b","c","d"].map(url => ({url, candidate:true, checkedAt:"v2", conditions:[{field:"HOUSING"}]}));
    rows[3].conditions = [{field:"AGE"}];
    rows[3].documents = ["신청서"];
    const answers = new Map([["a",{revision:"v2", pending:true}], ["b",{revision:"v2", pending:false}],
        ["c",{revision:"v1", pending:false}]]);
    const urls = scope => filterCandidates(rows, scope, answers).map(item => item.url);
    assert.deepEqual(urls("guided"), ["a","b","c"]);
    assert.deepEqual(urls("new"), ["c"]);
    assert.deepEqual(urls("pending"), ["a"]);
    assert.deepEqual(urls("done"), ["b"]);
    assert.deepEqual(urls("documents"), ["d"]);
});
test("판단 이력은 같은 사업의 직전 결과만 비교한다", () => {
    const {reviewChanges} = require("../src/main/resources/static/notice-fit.js");
    const old = {programId:"p", noticeVersion:"v1", status:"추가 확인 필요", reasons:["나이 미확인"]};
    const other = {...old, programId:"q", noticeVersion:"v2", status:"조건 불일치"};
    const revised = {...old, noticeVersion:"v3", status:"조건 충족 가능", reasons:["연령 일치"]};
    const latest = {...revised, reasons:["거주지 일치"]};
    const changes = reviewChanges([latest, revised, other, old]);
    assert.equal(changes.size, 2);
    assert.equal(changes.get(revised), "공고 버전 변경 · 추가 확인 필요 → 조건 충족 가능");
    assert.equal(changes.get(latest), "판단 근거 변경");
    assert.equal(reviewChanges([{...old}, old]).size, 0);
});