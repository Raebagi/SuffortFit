const byId = id => document.getElementById(id);
function appendPreparationDescription(container, description) {
    if (!description?.trim()) return;
    const note = document.createElement("span");
    note.className = "preparation-description";
    note.textContent = description;
    container.append(note);
}
function noticeDetails(versionId, sessionId = null) {
    const details = document.createElement("details");
    const summary = document.createElement("summary");
    summary.textContent = "지원 대상·신청 방법·준비 서류 보기";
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
            if (response.status === 429) {
                content.textContent = response.headers.get("Retry-After") + "초 후 다시 열어주세요.";
                return;
            }
            if (!response.ok) throw new Error();
            const detail = await response.json();
            content.replaceChildren(...detail.evidence.map(text => {
                const paragraph = document.createElement("p");
                paragraph.textContent = text;
                return paragraph;
            }));
            if (!detail.evidence.length) content.textContent = "세부 내용은 원문을 확인해주세요.";
            if (details.closest("#entries")) {
                const source = document.createElement("a");
                source.href = detail.officialUrl;
                source.target = "_blank";
                source.rel = "noopener noreferrer";
                source.textContent = detail.title + " · 공식 원문 ↗";
                content.prepend(source);
            }
            const heading = document.createElement("strong");
            heading.textContent = "준비 서류";
            content.append(heading);
            if (sessionId && detail.documents?.length) {
                await showPreparationProgress(content, sessionId, versionId, "documents");
            } else if (detail.documents?.length) {
                const list = document.createElement("ul");
                for (const name of detail.documents) {
                    const item = document.createElement("li");
                    item.textContent = name;
                    list.append(item);
                }
                content.append(list);
            } else {
                const hint = document.createElement("p");
                hint.textContent = "원문에서 제출 서류를 확인하세요.";
                content.append(hint);
            }
            if (detail.steps?.length) {
                const title = document.createElement("strong");
                title.textContent = "신청 순서";
                content.append(title);
                if (sessionId) {
                    await showPreparationProgress(content, sessionId, versionId, "steps");
                } else {
                    const list = document.createElement("ol");
                    for (const step of detail.steps) {
                        const item = document.createElement("li");
                        item.textContent = step.title;
                        appendPreparationDescription(item, step.description);
                        list.append(item);
                    }
                    content.append(list);
                }
            }
            if (detail.applicationUrl) {
                const link = document.createElement("a");
                link.href = detail.applicationUrl;
                link.target = "_blank";
                link.rel = "noopener noreferrer";
                link.textContent = "공식 신청처에서 확인 · " + new URL(link.href).hostname;
                content.append(link);
            }
            if (sessionId) await showSubmission(content, sessionId, versionId);
            loaded = true;
        } catch {
            content.textContent = "상세 내용을 불러오지 못했습니다. 접었다가 다시 열어주세요.";
        } finally { loading = false; }
    };
    return details;
}
async function showSubmission(content, sessionId, versionId) {
    const path = "/chat/" + sessionId + "/versions/" + versionId + "/submission";
    const panel = document.createElement("section");
    panel.dataset.submissionVersion = versionId;
    const status = document.createElement("p");
    status.setAttribute("role", "status");
    const button = document.createElement("button");
    button.type = "button";
    const cancel = document.createElement("button");
    cancel.type = "button";
    cancel.className = "quiet";
    cancel.textContent = "신청 준비 취소";
    cancel.hidden = true;
    const start = document.createElement("button");
    start.type = "button";
    start.textContent = "내 신청 준비에 담기";
    start.hidden = true;
    start.onclick = () => change("PREPARING");
    panel.append(status, start, button, cancel);
    content.append(panel);
    let state;
    function render(value) {
        if (state && value.revision < state.revision) return;
        state = value;
        const submitted = state.status === "SUBMITTED_BY_USER";
        status.textContent = submitted ? "내가 제출했다고 기록한 공고입니다." : "기관에 신청한 뒤 여기에 제출 여부를 기록할 수 있어요.";
        button.textContent = submitted ? "내 제출 기록 취소" : "제출했어요";
        start.hidden = state.status !== "PREPARING" || state.explicitlyStarted;
        cancel.hidden = state.status !== "PREPARING" || state.revision === 0;
        if (state.status === "PREPARING" && state.explicitlyStarted) {
            status.textContent = "내 신청 준비에 담았습니다. 같은 상담에서 준비를 이어갈 수 있어요.";
        }
        if (state.status === "CANCELLED") {
            status.textContent = "신청 준비를 취소했습니다. 체크한 항목은 보관됩니다.";
            button.textContent = "신청 준비 다시 시작";
        }
    }
    panel.addEventListener("submission-saved", event => render(event.detail));
    async function load() {
        const response = await fetch(path, {cache:"no-store"});
        if (!response.ok) throw new Error();
        render(await response.json());
    }
    panel.addEventListener("preparation-changed", () => {
        load().catch(() => {
            state = null;
            status.textContent = "최신 제출 기록을 확인해주세요.";
            button.textContent = "다시 확인";
        });
    });
    async function change(next) {
        start.disabled = button.disabled = cancel.disabled = true;
        try {
            if (!state) { await load(); return; }
            const options = jsonPost({status:next, revision:state.revision});
            const response = await fetch(path, {...options, method:"PUT"});
            if (!response.ok) throw new Error();
            const saved = await response.json();
            if (id !== sessionId) return;
            for (const view of document.querySelectorAll("[data-submission-version]")) {
                if (view.dataset.submissionVersion === versionId) view.dispatchEvent(new CustomEvent("submission-saved", {detail:saved}));
            }
            if (byId("prepared-panel").open) await loadPreparedNotices();
        } catch {
            state = null;
            status.textContent = "최신 제출 기록을 확인해주세요.";
            button.textContent = "다시 확인";
        } finally { start.disabled = button.disabled = cancel.disabled = false; }
    }
    button.onclick = () => change(state?.status === "PREPARING" ? "SUBMITTED_BY_USER" : "PREPARING");
    cancel.onclick = () => change("CANCELLED");
    button.disabled = true;
    try { await load(); }
    catch { status.textContent = "제출 기록을 불러오지 못했습니다."; button.textContent = "다시 확인"; }
    finally { button.disabled = false; }
}
async function showPreparationProgress(content, sessionId, versionId, kind) {
    const path = "/chat/" + sessionId + "/versions/" + versionId + "/" + kind;
    const panel = document.createElement("div");
    panel.className = "check-items";
    panel.dataset.preparationPath = path;
    const status = document.createElement("p");
    status.setAttribute("role", "status");
    content.append(status, panel);
    async function load() {
        const response = await fetch(path, {cache:"no-store"});
        if (!response.ok) throw new Error();
        render(await response.json());
    }
    panel.addEventListener("preparation-saved", event => render(event.detail));
    function render(items) {
        const labelText = kind === "steps" ? "개 신청 단계 완료" : "개 서류 준비 완료";
        status.textContent = items.filter(item => item.prepared).length + " / " + items.length + labelText;
        panel.replaceChildren(...items.map((item, index) => {
            const label = document.createElement("label");
            const box = document.createElement("input");
            box.type = "checkbox";
            box.checked = item.prepared;
            box.onchange = async () => {
                panel.querySelectorAll("input").forEach(input => input.disabled = true);
                try {
                    const options = jsonPost({prepared:box.checked, revision:item.revision});
                    const response = await fetch(path + "/" + item.id, {...options, method:"PUT"});
                    if (!response.ok) throw new Error();
                    const saved = await response.json();
                    if (id !== sessionId) return;
                    for (const view of document.querySelectorAll("[data-submission-version]")) {
                        if (view.dataset.submissionVersion === versionId) view.dispatchEvent(new Event("preparation-changed"));
                    }
                    for (const view of document.querySelectorAll("[data-preparation-path]")) {
                        if (view.dataset.preparationPath === path) {
                            view.dispatchEvent(new CustomEvent("preparation-saved", {detail:saved}));
                        }
                    }
                    if (byId("prepared-panel").open) await loadPreparedNotices();
                } catch {
                    try {
                        await load();
                        status.textContent += " · 최신 상태를 불러왔습니다. 선택을 확인해주세요.";
                    } catch {
                        status.textContent = "저장 상태를 확인할 수 없습니다. 새로고침해주세요.";
                    }
                }
            };
            label.append(box, " " + (kind === "steps" ? (index + 1) + ". " : "") + item.name);
            appendPreparationDescription(label, item.description);
            return label;
        }));
    }
    await load();
}

let noticeRequest = 0;
function noticeQuestions(notice) {
    const panel = document.createElement("details");
    panel.className = "notice-questions";
    const summary = document.createElement("summary");
    summary.textContent = "이 공고에 질문하기";
    panel.append(summary);
    for (const question of ["신청 대상은 누구예요?", "언제까지 신청해요?", "준비 서류는요?", "어떻게 신청해요?"]) {
        const button = document.createElement("button");
        button.type = "button";
        button.className = "quiet";
        button.textContent = question;
        button.onclick = () => sendMessage("[" + notice.title + "] " + question, null, true);
        panel.append(button);
    }
    return panel;
}

function groupNoticeCards(panel, cards) {
    const current = document.createElement("section");
    const previous = document.createElement("details");
    const explanation = document.createElement("p");
    explanation.className = "no-current-notice";
    explanation.textContent = "현재 확인해 볼 공고가 없어요. 아래에서 마감일과 맞지 않는 조건을 확인할 수 있어요.";
    current.className = previous.className = "notice-group";
    current.append(document.createElement("h3"));
    previous.append(document.createElement("summary"));
    for (const card of cards) {
        const secondary = card.dataset.recruitmentStatus === "CLOSED" || card.dataset.mismatch === "true";
        (secondary ? previous : current).append(card);
    }
    panel.replaceChildren(current, explanation, previous);
}

function filterNotices() {
    const selected = byId("notice-period").value;
    const category = byId("notice-category").value;
    const region = byId("notice-region").value;
    const words = byId("notice-query").value.normalize("NFC").trim().toLocaleLowerCase("ko-KR").split(/\s+/).filter(Boolean);
    const cards = byId("official-notices").querySelectorAll(".notice-group > article");
    let visible = 0;
    for (const card of cards) {
        card.hidden = Boolean((selected && card.dataset.recruitmentStatus !== selected)
                || (category && card.dataset.category !== category)
                || (region && card.dataset.region !== region)
                || words.some(word => !card.dataset.searchText.includes(word)));
        if (!card.hidden) visible++;
    }
    for (const group of byId("official-notices").querySelectorAll(".notice-group")) {
        const count = group.querySelectorAll(":scope > article:not([hidden])").length;
        group.hidden = count === 0;
        const secondary = group.tagName === "DETAILS";
        const label = secondary ? "마감 또는 조건 불일치" : "확인해 볼 공고";
        group.firstElementChild.textContent = label + " · " + count + "건";
        if (secondary && count && (selected || category || region || words.length)) group.open = true;
    }
    const explanation = byId("official-notices").querySelector(".no-current-notice");
    if (explanation) explanation.hidden = !visible || !byId("official-notices").querySelector("section.notice-group").hidden;
    byId("period-empty").hidden = !cards.length || visible > 0;
}
byId("notice-period").onchange = filterNotices;
byId("notice-category").onchange = filterNotices;
byId("notice-region").onchange = filterNotices;
byId("notice-query").oninput = filterNotices;
function clearNoticeFilters() {
    byId("notice-query").value = "";
    byId("notice-category").value = "";
    byId("notice-region").value = "";
    byId("notice-period").value = "";
}
byId("clear-period").onclick = () => {
    clearNoticeFilters();
    filterNotices();
    byId("notice-query").focus();
};
async function loadNotices() {
    if (!byId("official-panel").open) return;
    const panel = byId("official-notices");
    byId("period-empty").hidden = true;
    const sequence = ++noticeRequest;
    const sessionId = id;
    try {
        const response = await fetch(sessionId ? "/chat/" + sessionId + "/official-matches" : "/api/v1/official-notices", {cache:"no-store"});
        if (response.status === 429 && sequence === noticeRequest && sessionId === id) {
            panel.textContent = response.headers.get("Retry-After") + "초 후 다시 열어주세요.";
            return;
        }
        if (response.status === 503 && sequence === noticeRequest && sessionId === id) {
            panel.textContent = "공식 출처 장애로 공고를 조회할 수 없습니다. 잠시 후 다시 확인해주세요.";
            return;
        }
        if (!response.ok) throw new Error();
        const data = await response.json();
        if (sequence !== noticeRequest || sessionId !== id) return;
        const notices = sessionId ? data.candidates : data.map(notice => ({notice}));
        groupNoticeCards(panel, notices.map(({notice, assessment, reasons, guided, interview, askHousing}) => {
            const article = document.createElement("article");
            article.dataset.recruitmentStatus = notice.recruitmentStatus ?? "UNKNOWN";
            article.dataset.category = notice.category;
            article.dataset.mismatch = String(assessment === "조건 불일치");
            article.dataset.region = notice.ansanOnly === true ? "ANSAN_ONLY" : notice.ansanOnly === false ? "OTHER" : "";
            article.dataset.searchText = [notice.title, notice.agency].join(" ").normalize("NFC").toLocaleLowerCase("ko-KR");
            const link = document.createElement("a");
            link.href = notice.officialUrl;
            link.textContent = "공식 원문 ↗";
            link.setAttribute("aria-label", notice.title + " 공식 원문 새 창에서 열기");
            const meta = document.createElement("div");
            meta.className = "notice-meta";
            const recruitment = document.createElement("strong");
            recruitment.textContent = notice.status;
            meta.append(recruitment, link);
            const title = document.createElement("h4");
            title.textContent = notice.title;
            link.target = "_blank";
            link.rel = "noopener noreferrer";
            const period = document.createElement("p");
            const warning = {
                CHANGED: "공식 원문의 신청 기간이 변경됐습니다. 원문에서 최신 일정을 확인해주세요.",
                UNAVAILABLE: "공식 사이트에 연결하지 못했습니다.",
                UNREADABLE: "원문에서 공고 번호와 신청 기간을 확인할 수 없었습니다."
            }[notice.periodCheckResult];
            period.textContent = (warning ? "기존 확인 기간 " : "신청 기간 ") + (notice.start ?? "시작일 확인 필요") + " ~ " + (notice.end ?? "종료일 미정");
            const source = document.createElement("small");
            source.textContent = notice.agency + " · 원문 확인 " + new Date(notice.verifiedAt).toLocaleString("ko-KR", {timeZone:"Asia/Seoul"}) + " (한국시간)";
            article.append(meta, title, period, source);
            if (assessment) {
                const evaluation = document.createElement("div");
                evaluation.className = "personal-assessment";
                const status = document.createElement("strong");
                status.textContent = assessment;
                const reasonList = document.createElement("ul");
                for (const reason of reasons) {
                    const item = document.createElement("li");
                    item.textContent = reason;
                    reasonList.append(item);
                }
                evaluation.append(status);
                if (reasonList.childElementCount) evaluation.append(reasonList);
                else if (interview?.steps.length) evaluation.append(" · 아래 면접 지원 질문에 답해주세요.");
                article.append(evaluation);
            }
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
            if (askHousing) {
                const button = document.createElement("button");
                button.textContent = "이 공고의 거주 형태 조건 확인";
                button.onclick = () => {
                    byId("profile-summary").open = true;
                    byId("housing-edit").hidden = false;
                    byId("housing-choice").focus();
                };
                article.append(button);
            }
            if (sessionId && !byId("match-profile").hidden) article.append(noticeQuestions(notice));
            article.append(noticeDetails(notice.versionId, sessionId));
            if (sessionId && interview) {
                article.append(interviewQuestions(sessionId, interview));
                article.append(preparationChecklist(notice, "ansan-interview-2026-v1"));
            }
            if (sessionId && guided) {
                article.append(rentReviewPanel(notice, id));
            }
            return article;
        }));
        filterNotices();
        if (!notices.length) panel.textContent = data.state === "NO_MATCH" ? "확인한 지역과 관심 분야에 해당하는 공식 공고가 없습니다." : "현재 검토된 공식 공고가 없습니다.";
    } catch { if (sequence !== noticeRequest || sessionId !== id) return; panel.textContent = "공고를 불러오지 못했습니다. 접었다가 다시 열어주세요."; }
};
byId("official-panel").ontoggle = loadNotices;
const key = "supportfit.chat.id";
let id = sessionStorage.getItem(key);
let lastDate = "";
let sending = false;
let pendingTurn = null;
function bindChecklist(panel, program) {
    const progress = panel.querySelector('[role=status]');
    const items = panel.querySelector('.check-items');
    let checklistLoad = 0;
    const checklistUrl = (suffix = "") => "/chat/" + id + "/checklist" + suffix + "?program=" + program;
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
let displayedProfileMatches = null;
function renderAge(view) {
    ageVersion = view.profileVersion;
    byId("age-review").hidden = view.state !== "PROPOSED";
    const currentYear = Number(new Intl.DateTimeFormat("en", {year:"numeric", timeZone:"Asia/Seoul"}).format(new Date()));
    byId("age-years").min = currentYear - 120;
    byId("age-years").max = currentYear;
    byId("age-years").value = view.birthYear ?? "";
    byId("age-label").textContent = view.state === "PROPOSED" && view.birthYear != null
        ? "말씀하신 출생연도가 맞나요?" : "몇 년생이세요?";
}
byId("change-region").onclick = () => {
    byId("tools-toggle").setAttribute("aria-expanded", "true");
    byId("profile-summary").open = true;
    byId("region-choice").focus();
};
byId("change-year").onclick = () => byId("edit-age").click();
byId("edit-age").onclick = () => {
    byId("tools-toggle").setAttribute("aria-expanded", "false");
    byId("official-panel").open = false;
    byId("age-review").hidden = false;
    byId("age-years").focus();
};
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
    if (age.birthYear != null) {
        if (age.state === "PROPOSED") return age.birthYear + "년생 · 확인 필요";
        const year = Number(byId("age-years").max);
        const turns = year - age.birthYear;
        return age.birthYear + "년생 · 올해 만 " + turns + "세가 됩니다.";
    }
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
        await refreshProfile({showResults:true});
        byId("notice").textContent = interests.length ? "관심 분야를 저장했습니다." : "관심 분야 선택을 해제했습니다.";
    } catch (error) { report(error); }
    finally { button.disabled = false; }
};
async function saveRegion(region) {
    const controls = [...document.querySelectorAll("#region-edit button, #region-confirm button")];
    if (controls.some(button => button.disabled)) return;
    controls.forEach(button => button.disabled = true);
    try {
        const options = jsonPost({expectedProfileVersion:ageVersion, region});
        options.method = "PATCH";
        await request("/chat/" + id + "/region", options);
        await refreshProfile({showResults:true});
        if (!byId("age-review").hidden) byId("age-years").focus();
        byId("notice").textContent = "지역 선택을 반영했습니다.";
    } catch (error) { report(error); }
    finally { controls.forEach(button => button.disabled = false); }
}
byId("region-edit").onsubmit = event => {
    event.preventDefault();
    return saveRegion(byId("region-choice").value);
};
byId("region-confirm").onsubmit = event => {
    event.preventDefault();
    if (event.submitter) return saveRegion(event.submitter.value);
};
let expiryTimer;
let expiryDeadline;
function expireChatIfDue() {
    if (!id || !expiryDeadline || Date.now() < expiryDeadline) return;
    reset();
    byId("notice").textContent = "상담 보관 시간이 만료됐습니다. 새 상담을 시작해주세요.";
}
document.addEventListener("visibilitychange", () => {
    if (!document.hidden) expireChatIfDue();
});
window.addEventListener("pageshow", expireChatIfDue);
function scheduleChatExpiry(expiresAt, serverDate) {
    clearTimeout(expiryTimer);
    const until = Date.parse(expiresAt);
    if (!Number.isFinite(until)) { expiryDeadline = null; return; }
    const now = Date.parse(serverDate);
    // HTTP Date is rounded to seconds. Allow the remainder of that second.
    const delay = Math.max(0, Number.isFinite(now) ? until - now + 1000 : until - Date.now());
    expiryDeadline = Date.now() + delay;
    expiryTimer = setTimeout(expireChatIfDue, delay);
}
async function refreshProfile({showResults = false} = {}) {
    const sessionId = id;
    const response = await request("/chat/" + sessionId + "/profile-summary");
    const profile = await response.json();
    if (id !== sessionId) return;
    scheduleChatExpiry(profile.expiresAt, response.headers.get("Date"));
    const expiry = byId("session-expiry");
    expiry.dateTime = profile.expiresAt ?? "";
    expiry.textContent = profile.expiresAt
        ? new Date(profile.expiresAt).toLocaleString("ko-KR", {timeZone:"Asia/Seoul"}) + " (한국시간)"
        : "확인 필요";
    renderAge(profile.age);
    byId("region-choice").value = profile.region?.region ?? "";
    const regionPrompt = byId("region-confirm");
    const revealRegion = regionPrompt.hidden && profile.region?.state === "PROPOSED";
    regionPrompt.hidden = ["CONFIRMED", "SKIPPED"].includes(profile.region?.state);
    const ageReviewed = ["CONFIRMED", "SKIPPED"].includes(profile.age.state);
    byId("age-review").hidden = !regionPrompt.hidden || ageReviewed;
    const step = !regionPrompt.hidden ? 0 : ageReviewed ? 2 : 1;
    const regionText = {ANSAN:"안산시", OTHER:"그 외 지역", SKIP:"지역 선택 건너뜀"}[profile.region?.region];
    const prompt = byId("profile-prompt");
    if (step === 0) prompt.textContent = "어디에 살고 계신가요? 거주 지역과 출생연도를 알려주시면 관련 공고를 찾아드려요.";
    if (step === 1) prompt.textContent = regionText + (profile.age.birthYear != null
        ? " · 대화에서 읽은 출생연도를 확인해주세요." : " · 태어난 해를 네 자리로 입력해주세요.");
    if (step === 2) prompt.textContent = [regionText, describeAge(profile.age)].filter(Boolean).join(" · ");
    byId("show-matches").hidden = step !== 2;
    document.querySelectorAll(".journey li").forEach((item, index) => {
        if (index === step) item.setAttribute("aria-current", "step");
        else item.removeAttribute("aria-current");
    });
    const ready = regionPrompt.hidden && ageReviewed;
    byId("match-profile").hidden = !ready;
    const yearText = profile.age.birthYear == null ? describeAge(profile.age) : profile.age.birthYear + "년생";
    const fields = interestBoxes.filter(box => profile.interests.includes(box.value))
        .map(box => box.parentElement.textContent.trim());
    byId("match-facts").textContent = [regionText, yearText, fields.join(", ") || "전체 분야"].join(" · ");
    const openingResults = ready && (showResults || displayedProfileMatches !== sessionId);
    const alreadyOpen = byId("official-panel").open;
    if (openingResults) {
        byId("tools-toggle").setAttribute("aria-expanded", "false");
        displayedProfileMatches = sessionId;
        byId("show-matches").click();
    }
    if (revealRegion) byId("thread").scrollTop = byId("thread").scrollHeight;
    byId("region-state").textContent = {PROPOSED:"대화에서 안산시를 읽었습니다. 거주 지역이 맞나요?", CONFIRMED:"확인됨", SKIPPED:"건너뜀"}[profile.region?.state] ?? "";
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
    if (alreadyOpen) await loadNotices();
    if (byId("review-history").open) await loadReviewHistory();
    byId("summary-age").textContent = describeAge(profile.age);
    const housing = profile.housing;
    byId("housing-edit").hidden = !housing;
    if (housing) byId("housing-choices")?.remove();
    byId("housing-choice").value = housing?.value ?? housing?.state ?? "";
    byId("summary-housing").textContent = housing?.state === "CONFIRMED"
        ? housingNames[housing.value] + " · 확인됨" : missingText[housing?.state] ?? "아직 입력하지 않았습니다.";
}
async function reviewAge(birthYear) {
    try {
        const options = jsonPost({expectedProfileVersion:ageVersion, birthYear});
        options.method = "PATCH";
        await request("/chat/" + id + "/age", options);
        await refreshProfile({showResults:true});
        byId("notice").textContent = birthYear === null ? "나이 확인을 건너뛰었습니다." : "출생연도를 저장했습니다.";
    } catch (error) { report(error); }
}
byId("age-review").onsubmit = event => {
    event.preventDefault();
    reviewAge(byId("age-years").valueAsNumber);
};
byId("skip-age").onclick = () => reviewAge(null);
const timeFormat = new Intl.DateTimeFormat("ko-KR", {hour:"numeric", minute:"2-digit"});
const dateFormat = new Intl.DateTimeFormat("ko-KR", {dateStyle:"long"});

byId("show-matches").onclick = () => {
    byId("official-panel").open = true;
    const heading = byId("official-heading");
    heading.focus({preventScroll:true});
    heading.scrollIntoView({block:"nearest"});
};
byId("tools-toggle").onclick = event => {
    const button = event.currentTarget;
    button.setAttribute("aria-expanded", String(button.getAttribute("aria-expanded") !== "true"));
};

function showChat(active) {
    byId("match-profile").hidden = true;
    byId("match-facts").textContent = "";
    byId("welcome").hidden = active;
    byId("thread").hidden = !active;
    byId("official-heading").textContent = active ? "내 상담 정보로 찾은 공식 공고" : "공식 공고 미리 보기";
    byId("show-prepared").hidden = !active;
    byId("prepared-status").value = "";
    byId("prepared-empty").hidden = true;
    byId("prepared-panel").hidden = !active;
    byId("prepared-panel").open = false;
    byId("prepared-list").replaceChildren();
    byId("review-history").hidden = !active;
    byId("review-history").open = false;
    byId("review-records").replaceChildren();
    byId("official-panel").open = false;
    byId("official-notices").replaceChildren();
    byId("profile-summary").hidden = !active;
    byId("composer").hidden = !active;
    byId("erase").hidden = !active;
    byId("consent").hidden = active;
}
function reset() {
    clearTimeout(expiryTimer);
    expiryDeadline = null;
    byId("pending-content").textContent = "";
    byId("turn-progress").hidden = true;
    clearNoticeFilters();
    byId("period-empty").hidden = true;
    byId("session-expiry").removeAttribute("datetime");
    byId("session-expiry").textContent = "";
    byId("retry-restore").hidden = true;
    byId("show-matches").hidden = true;
    byId("region-confirm").hidden = true;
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
    const sessionId = id;
    const response = await fetch(path, {cache:"no-store", ...options});
    if (!response.ok) {
        if (response.status === 504) throw new Error("응답 시간이 초과됐어요. 같은 메시지를 다시 보내주세요.");
        if (response.status === 429) {
            const seconds = Number(response.headers.get("Retry-After"));
            throw new Error(seconds > 0 ? seconds + "초 후 메시지를 다시 보내주세요." : "잠시 후 다시 보내주세요.");
        }
        if (response.status === 401 || response.status === 404) {
            if (id === sessionId) reset();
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
    byId("next-questions")?.remove();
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
        sender.textContent = "지원핏";
        const group = document.createElement("div");
        group.append(sender, bubble, time);
        if (entry.noticeVersionId) {
            const detail = noticeDetails(entry.noticeVersionId, id);
            detail.querySelector("summary").textContent = "답변 근거와 신청 준비 보기";
            group.append(detail);
        }
        const search = entry.content.match(/^안산시청 제목 검색 · (.+)/);
        const titles = entry.content.startsWith("어떤 공고가 궁금하세요?") ? entry.content.split("\n· ").slice(1) : [];
        if (entry.noticeVersionId || search || titles.length) {
            const actions = document.createElement("div");
            actions.id = "next-questions";
            actions.className = "notice-questions";
            const range = entry.content.match(/\n(\d+)건 중 \d+~(\d+)번째/);
            const searchActions = ["전체 결과와 원문 보기"];
            if (range && Number(range[1]) > Number(range[2])) searchActions.push("더 보여줘");
            const labels = titles.length ? titles : search ? searchActions : ["지원 대상은요?", "마감은요?", "준비 서류는요?", "신청 방법은요?", "다른 공고"];
            for (const label of labels) {
                const button = document.createElement("button");
                button.type = "button";
                button.className = "quiet";
                button.textContent = label;
                button.onclick = () => search && label === searchActions[0]
                    ? document.dispatchEvent(new CustomEvent("ansan-search", {detail: search[1]}))
                    : sendMessage(titles.length ? "[" + label + "]" : label, null, true);
                actions.append(button);
            }
            group.append(actions);
        }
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
        byId("region-confirm").querySelector("button").focus();
    } catch (error) { report(error); }
    finally { byId("start").disabled = false; }
};
byId("starter-prompts").onclick = event => {
    const button = event.target.closest("button");
    const input = byId("message");
    if (!button || input.value || sending) return;
    input.value = button.textContent;
    input.focus();
};

byId("composer").onsubmit = async event => {
    event.preventDefault();
    await sendMessage(byId("message").value, null);
};
async function sendMessage(content, respondingTo, preserveDraft = false) {
    byId("official-panel").open = false;
    const sessionId = id;
    const input = byId("message");
    if (sending || !content.trim()) return;
    sending = true;
    input.readOnly = true;
    const progress = byId("turn-progress");
    byId("pending-content").textContent = content;
    progress.hidden = false;
    byId("thread").scrollTop = byId("thread").scrollHeight;
    byId("erase").disabled = byId("send").disabled = true;
    try {
        if (!pendingTurn || pendingTurn.content !== content || pendingTurn.respondingTo !== respondingTo) {
            pendingTurn = {content, respondingTo, key:crypto.randomUUID()};
        }
        const options = jsonPost({content, respondingTo});
        options.headers["Idempotency-Key"] = pendingTurn.key;
        const turn = await (await request("/chat/" + id + "/messages", options)).json();
        if (id !== sessionId) return;
        pendingTurn = null;
        progress.hidden = true;
        append(turn);
        append(turn.reply);
        if (!respondingTo && !preserveDraft) input.value = "";
        byId("notice").textContent = "";
        await refreshProfile();
    } catch (error) {
        report(error);
        if (pendingTurn && error instanceof TypeError) byId("notice").textContent = "전송 결과를 확인하지 못했습니다. 같은 메시지나 선택지를 다시 보내세요.";
    } finally {
        progress.hidden = true;
        byId("pending-content").textContent = "";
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
    const sessionId = id;
    const retry = byId("retry-restore");
    retry.hidden = true;
    byId("consent").hidden = true;
    try {
        const history = await (await request("/chat/" + sessionId + "/messages")).json();
        if (id !== sessionId) return;
        byId("entries").replaceChildren();
        lastDate = "";
        history.forEach(append);
        showChat(true);
        await refreshProfile();
        byId("notice").textContent = "";
    } catch (error) {
        if (id === sessionId) {
            byId("notice").textContent = "상담 기록을 불러오지 못했어요. 연결을 확인하고 다시 시도해주세요.";
            retry.hidden = false;
        } else {
            report(error);
        }
    }
}
byId("retry-restore").onclick = restore;
restore();

let historyRequest = 0;
async function loadReviewHistory() {
    const container = byId("review-records");
    const sessionId = id;
    const sequence = ++historyRequest;
    if (!sessionId || !byId("review-history").open) return;
    try {
        const response = await fetch("/chat/" + sessionId + "/official-review-history", {cache:"no-store"});
        if (!response.ok) throw new Error();
        const records = await response.json();
        if (sequence !== historyRequest || sessionId !== id) return;
        container.replaceChildren(...records.map(record => {
            const article = document.createElement("article");
            const link = document.createElement("a");
            link.href = record.officialUrl;
            link.textContent = record.title;
            link.target = "_blank";
            link.rel = "noopener noreferrer";
            const result = document.createElement("p");
            result.textContent = new Date(record.evaluatedAt).toLocaleString("ko-KR") + " · " + record.status
                    + (record.stale ? " · 정보 변경 후 재확인 필요" : "");
            const reasons = document.createElement("p");
            reasons.textContent = record.reasons.join(" ");
            article.append(link, result, reasons, noticeDetails(record.noticeVersion));
            return article;
        }));
        if (!records.length) container.textContent = "아직 저장된 판단이 없습니다. 공고 조건 확인을 마치면 여기에 남습니다.";
    } catch {
        if (sequence === historyRequest && sessionId === id) container.textContent = "기록을 불러오지 못했습니다. 접었다가 다시 열어주세요.";
    }
}
byId("review-history").ontoggle = loadReviewHistory;

function interviewQuestions(sessionId, review) {
    const section = document.createElement("section");
    for (const step of review.steps) {
        const label = document.createElement("label");
        label.textContent = step.question + " ";
        const select = document.createElement("select");
        select.append(new Option("선택해주세요", ""));
        for (const [value, text] of [["YES","예"],["NO","아니요"],["UNKNOWN","모르겠어요"]]) {
            select.append(new Option(text, value));
        }
        select.value = step.answer ?? "";
        select.options[0].disabled = true;
        select.onchange = async () => {
            section.querySelectorAll("select").forEach(item => item.disabled = true);
            try {
                const options = jsonPost({answer:select.value, revision:review.revision});
                options.method = "PUT";
                const response = await request("/chat/" + sessionId + "/interview-review/" + step.field, options);
                const entries = await response.json();
                if (id === sessionId) entries.forEach(append);
            } catch (error) { report(error); }
            finally {
                if (id === sessionId) {
                    await loadNotices();
                    if (byId("review-history").open) await loadReviewHistory();
                }
            }
        };
        label.append(select);
        section.append(label);
    }
    return section;
}

byId("show-prepared").onclick = () => {
    byId("tools-toggle").setAttribute("aria-expanded", "true");
    const panel = byId("prepared-panel");
    panel.open = true;
    panel.querySelector("summary").focus();
    panel.scrollIntoView({block:"nearest"});
};

function filterPreparedNotices() {
    const status = byId("prepared-status").value;
    const cards = byId("prepared-list").querySelectorAll("article[data-version]");
    let visible = 0;
    for (const card of cards) {
        card.hidden = Boolean(status && status !== card.dataset.status);
        if (!card.hidden) visible++;
    }
    byId("prepared-empty").hidden = cards.length === 0 || visible > 0;
}
byId("prepared-status").onchange = filterPreparedNotices;

let preparedRequest = 0;
async function loadPreparedNotices() {
    const sessionId = id;
    const sequence = ++preparedRequest;
    const list = byId("prepared-list");
    if (!sessionId || !byId("prepared-panel").open) return;
    try {
        const response = await request("/chat/" + sessionId + "/prepared-notices");
        const notices = await response.json();
        if (sequence !== preparedRequest || id !== sessionId) return;
        const existing = new Map([...list.children].map(article => [article.dataset.version, article]));
        const rows = notices.map(notice => {
            const progressText = (notice.total ? notice.prepared + " / " + notice.total + "개 서류 준비 완료" : "등록된 준비 서류 없음")
                    + (notice.totalSteps ? " · 신청 단계 " + notice.completedSteps + " / " + notice.totalSteps + "개 완료" : "")
                    + (notice.submittedByUser ? " · 내가 제출했다고 기록함" : "")
                    + (notice.status === "CANCELLED" ? " · 신청 준비 취소" : "")
                    + (notice.current ? "" : " · 이전 버전");
            const previous = existing.get(notice.versionId);
            if (previous) {
                previous.dataset.status = notice.status;
                previous.querySelector("p").textContent = progressText;
                return previous;
            }
            const article = document.createElement("article");
            article.dataset.version = notice.versionId;
            article.dataset.status = notice.status;
            const link = document.createElement("a");
            link.href = notice.officialUrl;
            link.target = "_blank";
            link.rel = "noopener noreferrer";
            link.textContent = notice.title + " · 원문 보기";
            const progress = document.createElement("p");
            progress.textContent = progressText;
            article.append(link, progress, noticeDetails(notice.versionId, sessionId));
            return article;
        });
        if (rows.some((row, index) => list.children[index] !== row) || list.children.length !== rows.length) {
            list.replaceChildren(...rows);
        }
        if (!notices.length) list.textContent = "공고 상세에서 ‘내 신청 준비에 담기’를 누르거나 준비 항목을 체크하면 여기에 표시됩니다.";
        filterPreparedNotices();
    } catch {
        if (sequence !== preparedRequest || id !== sessionId) return;
        byId("prepared-empty").hidden = true;
        list.textContent = "목록을 불러오지 못했습니다. 접었다가 다시 열어주세요.";
    }
}
byId("prepared-panel").ontoggle = loadPreparedNotices;
