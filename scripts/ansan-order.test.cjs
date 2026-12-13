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
