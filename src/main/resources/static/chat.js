const byId = id => document.getElementById(id);
const key = "supportfit.chat.id";
let id = sessionStorage.getItem(key);
let lastDate = "";
let sending = false;
const timeFormat = new Intl.DateTimeFormat("ko-KR", {hour:"numeric", minute:"2-digit"});
const dateFormat = new Intl.DateTimeFormat("ko-KR", {dateStyle:"long"});

function showChat(active) {
    byId("composer").hidden = !active;
    byId("erase").hidden = !active;
    byId("consent").hidden = active;
}
function reset() {
    id = null;
    sessionStorage.removeItem(key);
    byId("entries").replaceChildren();
    byId("message").value = "";
    byId("consent").reset();
    lastDate = "";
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
        byId("notice").textContent = "";
        byId("message").focus();
    } catch (error) { report(error); }
    finally { byId("start").disabled = false; }
};
byId("composer").onsubmit = async event => {
    event.preventDefault();
    const input = byId("message");
    if (sending || !input.value.trim()) return;
    sending = true;
    input.readOnly = true;
    byId("erase").disabled = byId("send").disabled = true;
    try {
        const turn = await (await request("/chat/" + id + "/messages", jsonPost({content:input.value}))).json();
        append(turn);
        append(turn.reply);
        input.value = "";
        byId("notice").textContent = "";
    } catch (error) { report(error); }
    finally {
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
    } catch (error) { report(error); }
}
restore();
