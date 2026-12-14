const test = require("node:test");
const assert = require("node:assert/strict");

test("고정 글 순서 변경은 허용하되 목록 수량과 제목이 맞을 때만 이전 글을 재사용한다", async () => {
    const {canReuseOlderEntries} = await import("./ansan-refresh.mjs");
    const date = "2026-12-14";
    const known = new Map(["1", "2", "3"].map(number => [number, {number, date, title:"공고" + number}]));
    const entries = new Map([["4", {}], ["2", known.get("2")], ["1", known.get("1")]]);
    const rows = [["2", date, "공고2"], ["1", date, "공고1"]];
    assert.equal(canReuseOlderEntries(known, entries, rows, 4), true);
    assert.equal(canReuseOlderEntries(known, entries, rows, 3), false);
    assert.equal(canReuseOlderEntries(known, entries, rows, 5), false);
    assert.equal(canReuseOlderEntries(known, entries, [["1", date, "수정"]], 4), false);
    assert.equal(canReuseOlderEntries(known, entries, [], 4), false);
});
