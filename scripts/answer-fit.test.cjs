const test = require("node:test");
const assert = require("node:assert/strict");
const {assessCandidate, orderCandidates} = require("../src/main/resources/static/notice-fit.js");

const profile = {region:{state:"CONFIRMED",region:"ANSAN"}};
const housing = {field:"HOUSING", expression:"무주택세대구성원", evidence:"무주택세대구성원"};
const a = {url:"a", checkedAt:"v1", conditions:[housing]};
const b = {...a, url:"b"};
const answers = new Map();
function rank(value) {
    answers.set("a", {revision:"v1",answers:{HOUSING:value}});
    return orderCandidates([b,a], profile, 2026, "2026-12-14", answers);
}

test("동일한 공고에서 일치, 불일치, 수정, 미확인을 즉시 다시 반영", () => {
    const yes = rank("일치");
    assert.equal(yes[0].url,"a");
    assert.deepEqual(yes[0].fit.notes,["무주택 요건 일치 (내 답변)"]);
    const no = rank("불일치");
    assert.equal(no[1].fit.priority,-1);
    assert.equal(no[0].fit.priority,1);
    assert.equal(rank("일치")[0].url,"a");
    assert.equal(rank("미확인")[1].fit.priority,1);
    assert.equal(rank(undefined)[1].fit.priority,1);
});

test("다른 URL, 변경된 공고, 다른 상담, 예외 조건에는 기존 답변을 적용하지 않는다", () => {
    rank("불일치");
    for (const item of [b, {...a,checkedAt:"v2"}, {...a,conditions:[{...housing,evidence:"일부 예외"}]}]) {
        assert.equal(assessCandidate(item,profile,2026,answers).priority,1);
    }
    assert.equal(assessCandidate(a,profile,2026,new Map()).priority,1);
});

test("부분 답변은 미확인 조건을 남기고 지난 접수 기간은 일치보다 우선", () => {
    rank("일치");
    const item = {...a,conditions:[housing,{field:"MEDIAN_INCOME",expression:"중위소득 150% 이하"}]};
    assert.deepEqual(assessCandidate(item,profile,2026,answers).notes,["무주택 요건 일치 (내 답변)","가구 소득 확인 필요"]);
    const expired = {...item,evidence:"접수기간: 2026.11.01 ~ 11.30"};
    assert.equal(orderCandidates([expired],profile,2026,"2026-12-14",answers)[0].fit.priority,-2);
});
