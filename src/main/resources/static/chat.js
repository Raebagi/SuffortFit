const byId = id => document.getElementById(id);
function noticeDetails(versionId) {
    const details = document.createElement("details");
    const summary = document.createElement("summary");
    summary.textContent = "지원 대상·내용·신청 방법 보기";
    const content = document.createElement("div");
    content.setAttribute("aria-live", "polite");
    details.append(summary, content);
    let loading = false;
    let loaded = false;
    details.ontoggle = async () => {
        if (!details.open || loading || loaded) return;
        loading = true;
        content.textContent = "공고 내용을 불러오는 중입니다.";
        try {
            const response = await fetch("/api/v1/official-notices/versions/" + encodeURIComponent(versionId));
            if (!response.ok) throw new Error();
            const detail = await response.json();
            content.replaceChildren(...detail.evidence.map(text => {
                const paragraph = document.createElement("p");
                paragraph.textContent = text;
                return paragraph;
            }));
            if (!detail.evidence.length) content.textContent = "세부 내용은 원문을 확인해주세요.";
            loaded = true;
        } catch {
            content.textContent = "상세 내용을 불러오지 못했습니다. 접었다가 다시 열어주세요.";
        } finally { loading = false; }
    };
    return details;
}
byId("official-panel").ontoggle = async () => {
    if (!byId("official-panel").open) return;
    const panel = byId("official-notices");
    try {
        const response = await fetch("/api/v1/official-notices");
        if (!response.ok) throw new Error();
        const notices = await response.json();
        panel.replaceChildren(...notices.map(notice => {
            const article = document.createElement("article");
            const link = document.createElement("a");
            link.href = notice.officialUrl;
            link.textContent = notice.title + " · 원문 보기";
            link.target = "_blank";
            link.rel = "noopener noreferrer";
            const period = document.createElement("p");
            const warning = {
                CHANGED: "공식 원문의 신청 기간이 변경됐습니다. 원문에서 최신 일정을 확인해주세요.",
                UNAVAILABLE: "공식 사이트에 연결하지 못했습니다.",
                UNREADABLE: "원문에서 공고 번호와 신청 기간을 확인할 수 없었습니다."
            }[notice.periodCheckResult];
            period.textContent = notice.status + (warning ? " · 기존 확인 기간 " : " · ") + notice.start + " ~ " + notice.end;
            const source = document.createElement("small");
            source.textContent = notice.agency + " · 원문 확인 " + new Date(notice.verifiedAt).toLocaleString("ko-KR", {timeZone:"Asia/Seoul"}) + " (한국시간)";
            article.append(link, period, source);
            if (warning) {
                const message = document.createElement("p");
                message.textContent = warning + " (확인 시도 " + new Date(notice.periodAttemptedAt)
                    .toLocaleString("ko-KR", {timeZone:"Asia/Seoul"}) + " 한국시간)";
                article.append(message);
            }
            if (notice.periodCheckedAt) {
                const check = document.createElement("p");
                check.textContent = "신청 기간 자동 확인 " + new Date(notice.periodCheckedAt)
                    .toLocaleString("ko-KR", {timeZone:"Asia/Seoul"}) + " (한국시간)";
                article.append(check);
            }
            article.append(noticeDetails(notice.versionId));
            if (id && notice.versionId === "00000000-0000-4000-8000-000000000005") {
                article.append(rentReviewPanel(notice, id));
            }
            return article;
        }));
        if (!notices.length) panel.textContent = "확인한 공식 공고가 없습니다.";
    } catch { panel.textContent = "공고를 불러오지 못했습니다. 접었다가 다시 열어주세요."; }
};
const key = "supportfit.chat.id";
let id = sessionStorage.getItem(key);
let lastDate = "";
let sending = false;
let pendingTurn = null;
function bindChecklist(panel, program) {
    const progress = panel.querySelector('[role=status]');
    const items = panel.querySelector('.check-items');
    let checklistLoad = 0;
    const checklistUrl = (suffix = "") => "/chat/" + id + "/sample-checklist" + suffix + "?program=" + program;
    function renderChecklist(view) {
        progress.textContent = view.steps.filter(step => step.done).length + " / " + view.steps.length + "개 준비 완료";
        items.replaceChildren(...view.steps.map(step => {
            const box = document.createElement("input");
            box.type = "checkbox";
            box.checked = step.done;
            box.onchange = async () => {
                const sequence = ++checklistLoad;
                items.querySelectorAll("input").forEach(input => input.disabled = true);
                try {
                    const options = jsonPost({expectedVersion:view.version, done:box.checked});
                    options.method = "PUT";
                    const result = await (await request(checklistUrl("/" + step.key), options)).json();
                    if (sequence === checklistLoad) renderChecklist(result);
                } catch (error) {
                    report(error);
                    if (id && sequence === checklistLoad) await loadChecklist();
                }
            };
            const label = document.createElement("label");
            label.append(box, " " + step.label);
            return label;
        }));
    }
    async function loadChecklist() {
        const sequence = ++checklistLoad;
        try {
            const view = await (await request(checklistUrl())).json();
            if (sequence === checklistLoad) renderChecklist(view);
        } catch (error) { report(error); }
    }
    panel.ontoggle = () => {
        if (id && panel.open) loadChecklist();
    };
    return () => {
        checklistLoad++;
        panel.open = false;
        items.replaceChildren();
        progress.textContent = '';
    };
}
const resetRent = bindChecklist(byId('checklist'), 'rent');
const resetWorkshop = bindChecklist(byId('workshop-checklist'), 'career-workshop');
let ageVersion = 0;
function toggleAgeDate() {
    const enabled = byId("age-basis").value === "INTERNATIONAL";
    byId("age-date-group").hidden = !enabled;
    byId("age-date").required = enabled;
    if (!enabled) byId("age-date").value = "";
}
byId("age-basis").onchange = toggleAgeDate;
function renderAge(view) {
    ageVersion = view.profileVersion;
    byId("age-review").hidden = !view.state || view.state === "SKIPPED";
    byId("age-years").value = view.years ?? "";
    byId("age-basis").value = view.ageBasis ?? "";
    toggleAgeDate();
    byId("age-date").value = view.ageAsOf ?? "";
    byId("age-label").textContent = view.state === "CONFIRMED" ? "확인한 나이" : "대화에서 읽은 나이가 맞나요?";
}
const housingNames = {MONTHLY_RENT:"월세", JEONSE:"전세", OWNED:"자가", OTHER:"그 외 거주 형태"};
const missingText = {UNKNOWN:"잘 모르겠어요", SKIPPED:"건너뜀"};
for (const [value, label] of Object.entries({...housingNames, ...missingText})) {
    byId("housing-choice").add(new Option(label, value));
}
byId("housing-edit").onsubmit = async event => {
    event.preventDefault();
    const button = event.currentTarget.querySelector("button");
    button.disabled = true;
    try {
        const options = jsonPost({expectedProfileVersion:ageVersion, answer:byId("housing-choice").value});
        options.method = "PATCH";
        await request("/chat/" + id + "/housing", options);
        await refreshProfile();
        byId("notice").textContent = "주거 유형을 수정하고 추천 결과를 갱신했습니다.";
    } catch (error) {
        report(error);
        if (id) try { await refreshProfile(); } catch (refreshError) { report(refreshError); }
    } finally { button.disabled = false; }
};
function describeAge(age) {
    if (!age.state) return "아직 입력하지 않았습니다.";
    if (missingText[age.state]) return missingText[age.state];
    if (age.state === "PROPOSED") return age.years + "세 · 사용자 확인 필요";
    if (age.ageBasis === "INTERNATIONAL" && age.ageAsOf) return "만 " + age.years + "세 · " + age.ageAsOf + " 기준";
    return age.years + "세 · 만 나이 여부와 기준일 확인 필요";
}
const interestBoxes = [...byId("interest-edit").querySelectorAll("input")];
byId("interest-edit").onsubmit = async event => {
    event.preventDefault();
    const button = event.currentTarget.querySelector("button");
    button.disabled = true;
    try {
        const interests = interestBoxes.filter(box => box.checked).map(box => box.value);
        const options = jsonPost({expectedProfileVersion:ageVersion, interests});
        options.method = "PATCH";
        await request("/chat/" + id + "/interests", options);
        await refreshProfile();
        byId("notice").textContent = interests.length ? "관심 분야를 저장했습니다." : "관심 분야 선택을 해제했습니다.";
    } catch (error) { report(error); }
    finally { button.disabled = false; }
};
async function refreshProfile() {
    const profile = await (await request("/chat/" + id + "/profile-summary")).json();
    for (const box of interestBoxes) box.checked = profile.interests.includes(box.value);
    const sample = profile.matchingSamples.find(item => item.programKey === "rent");
    const workshop = profile.matchingSamples.find(item => item.programKey === "career-workshop");
    const employment = byId("employment-sample");
    employment.hidden = !workshop;
    const introduction = byId("workshop-intro");
    introduction.replaceChildren();
    if (!workshop) byId("workshop-checklist").open = false;
    if (workshop) {
        const title = document.createElement("strong");
        title.textContent = workshop.title + " · 가상 공고";
        const status = document.createElement("p");
        status.textContent = workshop.status;
        const reasons = document.createElement("ul");
        for (const reason of workshop.reasons) {
            const item = document.createElement("li");
            item.textContent = reason;
            reasons.append(item);
        }
        introduction.append(title, status, reasons);
    }
    byId("housing-sample").hidden = !sample;
    byId("sample-empty").hidden = profile.matchingSamples.length > 0;
    if (!sample) byId("checklist").open = false;
    byId("sample-status").textContent = sample?.status ?? "";
    byId("sample-reasons").replaceChildren(...(sample?.reasons ?? []).map(reason => {
        const item = document.createElement("li");
        item.textContent = reason;
        return item;
    }));
    byId("sample-panel").hidden = false;
    renderAge(profile.age);
    byId("summary-age").textContent = describeAge(profile.age);
    const housing = profile.housing;
    byId("housing-edit").hidden = !housing;
    byId("housing-choice").value = housing?.value ?? housing?.state ?? "";
    byId("summary-housing").textContent = housing?.state === "CONFIRMED"
        ? housingNames[housing.value] + " · 확인됨" : missingText[housing?.state] ?? "아직 입력하지 않았습니다.";
}
async function reviewAge(years) {
    try {
        const ageBasis = years === null ? null : byId("age-basis").value || null;
        const ageAsOf = ageBasis === "INTERNATIONAL" ? byId("age-date").value : null;
        const options = jsonPost({expectedProfileVersion:ageVersion, years, ageBasis, ageAsOf});
        options.method = "PATCH";
        await request("/chat/" + id + "/age", options);
        await refreshProfile();
        byId("notice").textContent = years === null ? "나이 확인을 건너뛰었습니다." : "선택한 나이 정보를 저장했습니다.";
    } catch (error) { report(error); }
}
byId("age-review").onsubmit = event => {
    event.preventDefault();
    reviewAge(byId("age-years").valueAsNumber);
};
byId("skip-age").onclick = () => reviewAge(null);
const timeFormat = new Intl.DateTimeFormat("ko-KR", {hour:"numeric", minute:"2-digit"});
const dateFormat = new Intl.DateTimeFormat("ko-KR", {dateStyle:"long"});

function showChat(active) {
    byId("official-panel").open = false;
    byId("official-notices").replaceChildren();
    byId("profile-summary").hidden = !active;
    byId("composer").hidden = !active;
    byId("erase").hidden = !active;
    byId("consent").hidden = active;
}
function reset() {
    byId("interest-edit").reset();
    pendingTurn = null;
    byId("housing-edit").hidden = true;
    resetRent();
    resetWorkshop();
    byId("sample-panel").hidden = true;
    byId("sample-panel").open = false;
    byId("sample-reasons").replaceChildren();
    byId("sample-status").textContent = "";
    byId("profile-summary").open = false;
    byId("summary-age").textContent = byId("summary-housing").textContent = "아직 입력하지 않았습니다.";
    id = null;
    sessionStorage.removeItem(key);
    byId("entries").replaceChildren();
    byId("message").value = "";
    byId("consent").reset();
    lastDate = "";
    byId("age-review").hidden = true;
    showChat(false);
}
async function request(path, options = {}) {
    const response = await fetch(path, {cache:"no-store", ...options});
    if (!response.ok) {
        if (response.status === 401 || response.status === 404) {
            reset();
            throw new Error("상담이 종료됐습니다. 새 대화를 시작해주세요.");
        }
        throw new Error("요청 결과를 확인할 수 없어요. 새로고침해 대화 기록을 확인해주세요.");
    }
    return response;
}
function jsonPost(body) {
    return {method:"POST", headers:{"Content-Type":"application/json"}, body:JSON.stringify(body)};
}
function append(entry) {
    byId("housing-choices")?.remove();
    const date = new Date(entry.createdAt);
    const day = dateFormat.format(date);
    if (lastDate !== day) {
        const marker = document.createElement("p");
        marker.className = "day";
        marker.textContent = day;
        byId("entries").append(marker);
        lastDate = day;
    }
    const row = document.createElement("div");
    row.className = entry.role === "USER" ? "outgoing" : "incoming";
    const bubble = document.createElement("p");
    bubble.className = "bubble";
    bubble.textContent = entry.content;
    const time = document.createElement("time");
    time.dateTime = entry.createdAt;
    time.textContent = timeFormat.format(date);
    if (entry.role === "USER") {
        row.append(time, bubble);
    } else {
        const sender = document.createElement("strong");
        sender.textContent = "지원핏 · 연습 상담";
        const group = document.createElement("div");
        group.append(sender, bubble, time);
        if (entry.choices?.length) {
            const choices = document.createElement("div");
            choices.id = "housing-choices";
            for (const label of entry.choices) {
                const button = document.createElement("button");
                button.type = "button";
                button.className = "quiet";
                button.textContent = label;
                button.onclick = () => sendMessage(label, entry.id);
                choices.append(button);
            }
            group.append(choices);
        }
        row.append(group);
    }
    byId("entries").append(row);
    byId("thread").scrollTop = byId("thread").scrollHeight;
}
function report(error) { byId("notice").textContent = error.message; }
byId("consent").onsubmit = async event => {
    event.preventDefault();
    byId("start").disabled = true;
    try {
        const privacyVersion = await (await request("/chat/policy")).text();
        id = await (await request("/chat/sessions", jsonPost({consent:{privacyVersion, accepted:true}}))).json();
        sessionStorage.setItem(key, id);
        showChat(true);
        await refreshProfile();
        byId("notice").textContent = "";
        byId("message").focus();
    } catch (error) { report(error); }
    finally { byId("start").disabled = false; }
};
byId("composer").onsubmit = async event => {
    event.preventDefault();
    await sendMessage(byId("message").value, null);
};
async function sendMessage(content, respondingTo) {
    const input = byId("message");
    if (sending || !content.trim()) return;
    sending = true;
    input.readOnly = true;
    byId("erase").disabled = byId("send").disabled = true;
    try {
        if (!pendingTurn || pendingTurn.content !== content || pendingTurn.respondingTo !== respondingTo) {
            pendingTurn = {content, respondingTo, key:crypto.randomUUID()};
        }
        const options = jsonPost({content, respondingTo});
        options.headers["Idempotency-Key"] = pendingTurn.key;
        const turn = await (await request("/chat/" + id + "/messages", options)).json();
        pendingTurn = null;
        append(turn);
        append(turn.reply);
        if (!respondingTo) input.value = "";
        byId("notice").textContent = "";
        await refreshProfile();
    } catch (error) {
        report(error);
        if (pendingTurn) byId("notice").textContent = "전송 결과를 확인하지 못했습니다. 같은 메시지나 선택지를 다시 보내세요.";
    } finally {
        sending = input.readOnly = false;
        byId("erase").disabled = byId("send").disabled = false;
        input.focus();
    }
};
byId("message").onkeydown = event => {
    if (event.key === "Enter" && !event.shiftKey && !event.isComposing && event.keyCode !== 229) {
        event.preventDefault();
        byId("composer").requestSubmit();
    }
};
byId("erase").onclick = async () => {
    if (!confirm("이 상담과 대화 기록을 삭제할까요?")) return;
    try {
        await request("/chat/" + id, {method:"DELETE"});
        reset();
        byId("notice").textContent = "대화를 삭제했습니다.";
    } catch (error) { report(error); }
};
async function restore() {
    if (!id) return;
    byId("consent").hidden = true;
    try {
        const history = await (await request("/chat/" + id + "/messages")).json();
        history.forEach(append);
        showChat(true);
        await refreshProfile();
    } catch (error) { report(error); }
}
restore();
