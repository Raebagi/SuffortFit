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
