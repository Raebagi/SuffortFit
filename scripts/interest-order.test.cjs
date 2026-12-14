const test = require("node:test");
const assert = require("node:assert/strict");
const {orderCandidates, suggestInterest} = require("../src/main/resources/static/notice-fit.js");

test("교육 관심 분야에서 등록금과 부트캠프를 먼저 보여준다", () => {
    const entries = ["면접", "대학생 등록금 반값 지원", "AI 부트캠프"].map(title =>
        ({title, conditions:[{field:"RESIDENCE",expression:"안산시 거주"}]}));
    const profile = {interests:["EDUCATION"],region:{state:"CONFIRMED",region:"ANSAN"}};
    const ordered = orderCandidates(entries, profile, 2026, "2026-12-14");
    assert.equal(ordered.at(-1).title, "면접");
});

test("본인이 말한 관심 분야만 제안하고 모호한 복수 분야는 선택을 맡긴다", () => {
    assert.equal(suggestInterest("안산에 살고 2001년생인데 취업 준비 중이에요."), "EMPLOYMENT");
    assert.equal(suggestInterest("월세를 내고 있어요"), "HOUSING");
    assert.equal(suggestInterest("동생이 취업 준비 중이에요"), null);
    assert.equal(suggestInterest("취업 준비는 안 해요"), null);
    assert.equal(suggestInterest("월세를 내면서 구직 중이에요"), null);
});

test("선택한 분야를 우선하되 불일치와 지난 기간은 우선하지 않는다", () => {
    const profile = {age:{state:"CONFIRMED",birthYear:2001},region:{state:"CONFIRMED",region:"ANSAN"}};
    const home = {title:"주택",conditions:[{field:"RESIDENCE",expression:"안산시 거주"}]};
    const job = {title:"면접",conditions:[{field:"EMPLOYMENT",expression:"미취업"}]};
    const old = {...job, title:"취업 행사", evidence:"접수기간: 2026.01.01 ~ 2026.02.01"};
    const senior = {title:"노인일자리",conditions:[{field:"AGE",expression:"65세 이상"}]};
    const order = () => orderCandidates([home,job,old,senior],profile,2026,"2026-12-14").map(n=>n.title);
    assert.deepEqual(order(),["주택","면접","노인일자리","취업 행사"]);
    profile.interests=["EMPLOYMENT"];
    assert.deepEqual(order(),["면접","주택","노인일자리","취업 행사"]);
});
