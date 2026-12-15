const form = document.querySelector("#filters");
const state = document.querySelector("#state");
const key = document.querySelector("#key");
const results = document.querySelector("#results");
const statusText = document.querySelector("#status");
const names = {PENDING:"미검토", SELECTED:"상세 검토 대상", EXCLUDED:"제외", PUBLISHED:"게시 완료"};
let generation = 0;

async function request(options = {}, suffix = "") {
    const response = await fetch("/internal/discovery-candidates" + suffix + "?state=" + state.value, {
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
        if (value === state.value || value === "PUBLISHED") continue;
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
    if (state.value === "SELECTED") item.append(publicationForm(candidate));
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

function publicationForm(candidate) {
    const details = document.createElement("details");
    const heading = document.createElement("summary");
    heading.textContent = "원문 검토 후 게시";
    const editor = document.createElement("form");
    function field(name, title, input) {
        const label = document.createElement("label");
        label.textContent = title + " ";
        input.name = name;
        input.required = true;
        label.append(input);
        editor.append(label);
        return input;
    }
    function select(name, title, options) {
        const input = field(name, title, document.createElement("select"));
        input.add(new Option("선택", ""));
        for (const [value, label] of options) input.add(new Option(label, value));
    }
    field("agency","담당 기관",document.createElement("input")).maxLength = 120;
    select("category","지원 분야",Object.entries({HOUSING:"주거",EMPLOYMENT:"취업",EDUCATION:"교육",LIVING:"생활",STARTUP:"창업"}));
    select("region","거주 지역 조건",[["ANSAN","안산시 한정"],["OTHER","안산시 한정 조건 없음"]]);
    field("eligibility","원문에서 확인한 지원 조건",document.createElement("textarea")).maxLength = 2000;
    field("instructions","원문에서 확인한 신청 방법",document.createElement("textarea")).maxLength = 2000;
    const steps = field("steps","원문에서 확인한 신청 단계 (선택, 순서대로 한 줄에 하나씩)",document.createElement("textarea"));
    steps.required = false;
    steps.oninput = () => {
        const lines = steps.value.split("\n").map(line => line.trim()).filter(Boolean);
        steps.setCustomValidity(lines.length > 30 || lines.some(line => line.length > 200)
            ? "신청 단계는 최대 30개, 각 줄은 200자까지 입력하세요." : "");
    };
    const housing = document.createElement("fieldset");
    const legend = document.createElement("legend");
    legend.textContent = "원문에 명시된 거주 형태 조건 (해당 유형 모두 선택, 제한이 없거나 불분명하면 비워두세요)";
    housing.append(legend);
    for (const [value, title] of Object.entries({MONTHLY_RENT:"월세", JEONSE:"전세", OWNED:"자가", OTHER:"그 외 거주 형태"})) {
        const label = document.createElement("label");
        const input = document.createElement("input");
        input.type = "checkbox";
        input.value = value;
        label.append(input,title);
        housing.append(label);
    }
    editor.append(housing);
    const ageEnabled = document.createElement("input");
    ageEnabled.type = "checkbox";
    const ageLabel = document.createElement("label");
    ageLabel.append(ageEnabled, " 원문에서 기준일과 만 나이 범위를 확인했습니다");
    editor.append(ageLabel);
    const minAge = field("minAge", "최소 만 나이 (포함)", document.createElement("input"));
    const maxAge = field("maxAge", "최대 만 나이 (포함)", document.createElement("input"));
    const ageDate = field("ageDate", "공고의 만 나이 기준일", document.createElement("input"));
    for (const input of [minAge, maxAge]) {
        input.type = "number";
        input.min = 0;
        input.max = 120;
    }
    ageDate.type = "date";
    minAge.oninput = () => { maxAge.min = minAge.value || 0; };
    function showAgeCriteria() {
        for (const input of [minAge, maxAge, ageDate]) {
            input.disabled = !ageEnabled.checked;
            input.parentElement.hidden = !ageEnabled.checked;
        }
    }
    ageEnabled.onchange = showAgeCriteria;
    showAgeCriteria();
    const documents = field("documents","원문에서 확인한 준비 서류 (선택, 한 줄에 하나씩 · 해당 조건 포함)",document.createElement("textarea"));
    documents.required = false;
    documents.oninput = () => {
        const lines = documents.value.split("\n").map(line => line.trim()).filter(Boolean);
        documents.setCustomValidity(lines.length > 30 || lines.some(line => line.length > 200)
            ? "서류는 최대 30개, 각 줄은 200자까지 입력하세요." : "");
    };
    const applicationUrl = field("applicationUrl","원문에서 확인한 공식 신청 링크 (선택)",document.createElement("input"));
    applicationUrl.required = false;
    applicationUrl.type = "url";
    applicationUrl.maxLength = 2048;
    applicationUrl.placeholder = "https://";
    applicationUrl.oninput = () => {
        let valid = !applicationUrl.value;
        try {
            const url = new URL(applicationUrl.value);
            valid = url.protocol === "https:" && !url.username && !url.password;
        } catch { /* Empty is allowed. */ }
        applicationUrl.setCustomValidity(valid ? "" : "공식 신청처의 HTTPS 주소를 입력하세요.");
    };
    const dated = document.createElement("input");
    dated.type = "checkbox";
    const toggle = document.createElement("label");
    toggle.append(dated, " 원문에서 고정 접수 기간을 확인했습니다");
    editor.append(toggle);
    const start = field("startDate","접수 시작일",document.createElement("input"));
    const end = field("endDate","접수 종료일",document.createElement("input"));
    start.type = end.type = "date";
    function showDates() {
        for (const input of [start, end]) {
            input.disabled = !dated.checked;
            input.parentElement.hidden = !dated.checked;
        }
    }
    dated.onchange = showDates;
    start.oninput = () => { end.min = start.value; };
    showDates();
    const submit = document.createElement("button");
    submit.textContent = "공식 공고 목록에 게시";
    editor.append(submit);
    editor.onsubmit = async event => {
        event.preventDefault();
        const values = Object.fromEntries(new FormData(editor));
        const {region, documents:documentText, minAge, maxAge, ageDate, ...fields} = values;
        if (ageEnabled.checked) fields.ageRange = {min:Number(minAge), max:Number(maxAge), asOf:ageDate};
        fields.allowedHousing = Array.from(housing.querySelectorAll("input:checked"), input => input.value);
        fields.documents = documentText.split("\n").map(line => line.trim()).filter(Boolean);
        fields.steps = steps.value.split("\n").map(line => line.trim()).filter(Boolean);
        submit.disabled = true;
        try {
            await request({method:"POST", body:JSON.stringify({...fields, ansanOnly:region === "ANSAN",
                source:candidate.source, externalId:candidate.externalId, revision:candidate.revision})}, "/publish");
            await load();
            statusText.textContent += " · 게시 완료";
        } catch (error) { statusText.textContent = error.message; }
        finally { submit.disabled = false; }
    };
    details.append(heading, editor);
    return details;
}
