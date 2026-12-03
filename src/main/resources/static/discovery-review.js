const form = document.querySelector("#filters");
const state = document.querySelector("#state");
const key = document.querySelector("#key");
const results = document.querySelector("#results");
const statusText = document.querySelector("#status");
const names = {PENDING:"미검토", SELECTED:"상세 검토 대상", EXCLUDED:"제외"};
let generation = 0;

async function request(options = {}) {
    const response = await fetch("/internal/discovery-candidates?state=" + state.value, {
        ...options, cache:"no-store", headers:{"X-Review-Key":key.value, "Content-Type":"application/json"}
    });
    if (!response.ok) throw new Error(({403:"검토 키를 확인하세요.",404:"검토 기능을 활성화하세요.",
        409:"후보가 변경되었습니다. 다시 조회하세요."})[response.status] ?? "요청을 처리하지 못했습니다.");
    return response;
}

function render(candidate) {
    const item = document.createElement("article");
    const link = document.createElement("a");
    link.textContent = candidate.title;
    link.href = candidate.officialUrl;
    link.target = "_blank";
    link.rel = "noopener noreferrer";
    item.append(link);
    for (const [value, label] of Object.entries(names)) {
        if (value === state.value) continue;
        const button = document.createElement("button");
        button.textContent = label + "(으)로 이동";
        button.onclick = async () => {
            item.querySelectorAll("button").forEach(b => b.disabled = true);
            try {
                await request({method:"PUT",body:JSON.stringify({source:candidate.source, externalId:candidate.externalId,
                    revision:candidate.revision, state:value})});
                await load();
            } catch (error) { statusText.textContent = error.message; }
            finally { item.querySelectorAll("button").forEach(b => b.disabled = false); }
        };
        item.append(button);
    }
    return item;
}

async function load() {
    const current = ++generation;
    results.replaceChildren();
    statusText.textContent = "불러오는 중입니다.";
    try {
        const records = await (await request()).json();
        if (generation !== current) return;
        results.replaceChildren(...records.map(render));
        statusText.textContent = names[state.value] + " 후보 " + records.length + "건";
    } catch (error) { if (generation === current) statusText.textContent = error.message; }
}
form.onsubmit = event => { event.preventDefault(); load(); };
state.onchange = () => { if (key.value) load(); };
key.oninput = () => { generation++; results.replaceChildren(); statusText.textContent = ""; };
