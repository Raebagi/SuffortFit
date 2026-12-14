// Reuse older titles only when all additions explain the change in board size.
// Same-day posts and pinned notices may appear in a different order.
export function canReuseOlderEntries(known, entries, rows, total) {
    let additions = 0;
    for (const number of entries.keys()) if (!known.has(number)) additions++;
    if (known.size + additions !== total || !rows.length) return false;
    return rows.every(([number, date, title]) => {
        const old = known.get(number);
        return old?.date === date && old.title === title;
    });
}
