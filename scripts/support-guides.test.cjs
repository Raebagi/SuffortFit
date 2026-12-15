const test = require("node:test");
const assert = require("node:assert/strict");
const {matchGuides} = require("../src/main/resources/static/support-guides.js");

function matches(birthYear, interests = [], region = "ANSAN") {
    return matchGuides({age:{birthYear, state:"CONFIRMED"}, region:{region,state:"CONFIRMED"}, interests}, 2026);
}

test("안산 취업 준비자는 구직과 훈련 안내부터 보고 성인 교통비를 확인한다", () => {
    const ranked = matches(2001, ["EMPLOYMENT"]);
    assert.deepEqual(ranked.slice(0,3).map(m => m.guide.title), ["국민취업지원제도","국민내일배움카드","청년도전지원사업"]);
    assert.deepEqual(ranked.filter(m => m.guide.gyeonggi).map(m => m.guide.title), ["The 경기패스"]);
});

test("생일에 따라 대상이 달라지면 두 제도 모두 확인을 요청한다", () => {
    const transport = matches(2007).filter(m => m.guide.gyeonggi);
    assert.equal(transport.length, 2);
    assert.ok(transport.every(m => m.reason.includes("만 나이")));
    assert.equal(matches(2012).filter(m => m.guide.gyeonggi)[0].guide.min, 6);
});

test("지역을 추정하지 않고 확인 전 출생연도로 제도를 제외하지 않는다", () => {
    const results = matchGuides({age:{birthYear:1950,state:"PROPOSED"}, region:{region:"ANSAN",state:"PROPOSED"}}, 2026);
    assert.ok(results.some(m => m.guide.title === "청년도전지원사업"));
    assert.ok(!results.some(m => m.guide.gyeonggi));
    assert.equal(matches(2001, ["HOUSING"], "OTHER")[0].guide.title, "청년전용 버팀목전세자금");
});
