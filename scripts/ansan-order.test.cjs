const test = require("node:test");
const assert = require("node:assert/strict");
const {orderCandidates, assessNotice} = require("../src/main/resources/static/notice-fit.js");

const profile = {age:{state:"CONFIRMED", birthYear:2001}, region:{state:"CONFIRMED", region:"ANSAN"}};
const residence = {field:"RESIDENCE", expression:"안산시에 거주", evidence:"안산시에 거주"};
const age = (expression, evidence = expression) => ({field:"AGE", expression, evidence});

test("전체 후보에서 일치, 확인 필요, 조건 미추출, 충돌 순으로 정렬하고 동점은 최신순 유지", () => {
    const input = Array.from({length:12}, (_, i) => ({id:i, conditions:[]}));
    input[0].conditions = [residence, age("65세 이상")];
    input[1].conditions = [age("25세 이상")];
    input[2].conditions = [residence];
    input[10].conditions = [age("19~39세")];
    input[11].conditions = [residence, age("19~39세")];
    const ranked = orderCandidates(input, profile, 2026);
    assert.deepEqual(ranked.map(r => r.id), [11,2,10,1,3,4,5,6,7,8,9,0]);
    assert.equal(input[0].id, 0);
    assert.equal(ranked[3].fit.label, "추가 확인");
});

test("주민등록지와 거주지를 구분하고 예외 조항과 미확인 답변을 보류한다", () => {
    const registered = {...residence, expression:"안산시에 주민등록"};
    assert.equal(assessNotice([registered], profile, 2026).priority, 1);
    assert.equal(assessNotice([age("65세 이상", "65세 이상 또는 예외")], profile, 2026).priority, 1);
    assert.equal(assessNotice([age("19~39세")], {age:{state:"PROPOSED",birthYear:2001}}, 2026).priority, 1);
    assert.equal(assessNotice([residence], {region:{state:"CONFIRMED",region:"OTHER"}}, 2026).priority, -1);
});

test("발췌한 접수 종료일 다음 날부터만 우선순위를 낮춘다", () => {
    const priority = evidence => orderCandidates([{conditions:[residence], evidence}], profile, 2026, "2026-12-14")[0].fit.priority;
    assert.equal(priority("접수기간 : [1순위] 2026. 11. 23.(월) ∼ 11. 25.(수)"), -2);
    assert.equal(priority("모집기간: 2026.12.01 ~ 2026.12.13"), -2);
    for (const text of ["접수기간: 2026.12.1 ~ 12.14", "신청기간 : 매월 1일~15일", "근무기간: 2026.1.1~2.1",
            "접수기간: 2026.1.1 ~ 2.30", "신청기간: 2026.12.1~1.3", "신청기간: 2026.1.1~2.1 연장"]) {
        assert.equal(priority(text), 2);
    }
});

test("날짜 뒤에 접수 시각이 있어도 종료일 다음 날부터 지난 기간으로 표시", () => {
    const hwpx = {conditions:[residence], evidence:"[HWPX] 접수기간 : 2026. 11. 19.(목) ~ 11. 26.(목) 09:00~18:00"};
    assert.equal(orderCandidates([hwpx], profile, 2026, "2026-11-27")[0].fit.priority, -2);
    const notice = {conditions:[residence], evidence:"접수기간 : 2026. 11. 18.(수) 10:00 ~ 11. 26.(목) 18:00"};
    assert.equal(orderCandidates([notice], profile, 2026, "2026-11-27")[0].fit.priority, -2);
    assert.equal(orderCandidates([notice], profile, 2026, "2026-11-26")[0].fit.priority, 2);
});
test("PDF 일반 모집과 대기 접수 일정을 분리한다", () => {
    const evidence = "[PDF] 모집기간 : 2026.9.7 ~ 9.11\n[PDF] 미달 및 대기 접수기간 : 2026.9.14 ~ 9.16";
    const fit = today => orderCandidates([{conditions:[residence], evidence}], profile, 2026, today)[0].fit;
    assert.equal(fit("2026-09-10").inPeriod, true);
    assert.match(fit("2026-09-12").notes[0], /미달·대기 접수 2026-09-14부터/);
    assert.match(fit("2026-09-16").notes[0], /미달·대기 접수 2026-09-16까지/);
    assert.equal(fit("2026-09-17").priority, -2);
});

test("조건이 같으면 날짜상 접수 기간인 후보가 먼저 나온다", () => {
    const rows = ["", "접수기간 : 2026.12.14 ∼ 12.18"].map(evidence => ({conditions:[residence], evidence}));
    assert.equal(orderCandidates(rows, profile, 2026, "2026-12-15")[0].fit.inPeriod, true);
});
