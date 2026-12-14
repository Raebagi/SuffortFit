function candidateChecklist(url, revision, items = []) {
    const session = id;
    const params = new URL(url).searchParams;
    const board = params.get("bbs_code");
    const number = params.get("bbs_seq");
    const endpoint = "/chat/" + session + "/candidate-documents";
    const panel = document.createElement("details");
    panel.className = "candidate-checks";
    const summary = document.createElement("summary");
    summary.textContent = "본문에서 찾은 준비 서류" + (items.length ? " " + items.length + "항목" : "");
    const content = document.createElement("div");
    panel.append(summary, content);
    let sequence = 0;

    function render(names, checked) {
        const note = document.createElement("p");
        note.textContent = "원문에서 자동으로 발췌했어요. 해당자만 내는 서류와 추가 서류는 첨부파일을 확인하세요.";
        const progress = document.createElement("p");
        progress.setAttribute("role", "status");
        const update = () => {
            progress.textContent = checked.size + " / " + names.length + "항목 준비 완료";
        };
        content.replaceChildren(note);
        if (session) {
            content.append(progress);
            update();
        }
        names.forEach((name, position) => {
            if (!session) {
                const item = document.createElement("p");
                item.textContent = "· " + name;
                content.append(item);
                return;
            }
            const label = document.createElement("label");
            const input = document.createElement("input");
            input.type = "checkbox";
            input.checked = checked.has(position);
            label.append(input, " " + name);
            content.append(label);
            input.onchange = async () => {
                if (session !== id || !panel.isConnected) return;
                const done = input.checked;
                input.disabled = true;
                try {
                    const options = jsonPost({board, number, revision, position, done});
                    await request(endpoint, {...options, method:"PUT"});
                    if (id !== session) return;
                    if (done) checked.add(position);
                    else checked.delete(position);
                    update();
                    document.querySelectorAll(".candidate-checks[open]").forEach(other => {
                        if (other !== panel && other.dataset.source === url) other.open = false;
                    });
                    if (byId("prepared-panel").open && !byId("prepared-panel").contains(panel)) {
                        await loadPreparedNotices();
                    }
                    const card = panel.closest("article[data-candidate]");
                    if (card) {
                        card.querySelector("p").textContent = progress.textContent;
                        if (!checked.size) await loadPreparedNotices();
                    }
                } catch {
                    input.checked = !done;
                    progress.textContent = "저장하지 못했어요. 공고를 다시 열어 확인해주세요.";
                } finally {
                    input.disabled = false;
                }
            };
        });
    }

    panel.dataset.source = url;
    panel.ontoggle = async () => {
        const current = ++sequence;
        if (!panel.open) return;
        if (!session) return render(items, new Set());
        if (session !== id) return;
        content.textContent = "준비 상태를 확인하고 있어요.";
        try {
            const view = await (await request(endpoint + "/" + board + "/" + number)).json();
            if (sequence !== current || id !== session) return;
            if (revision !== view.revision || !view.items.length) {
                content.textContent = "본문이 바뀌었어요. 최신 공고에서 확인해주세요.";
                return;
            }
            render(view.items, new Set(view.done));
        } catch {
            if (sequence === current) content.textContent = "준비 서류를 불러오지 못했어요. 다시 열어주세요.";
        }
    };
    return panel;
}

function candidatePreparationCard(view) {
    const article = document.createElement("article");
    article.dataset.version = "candidate-" + view.board + "-" + view.number;
    article.dataset.status = "PREPARING";
    article.dataset.candidate = "true";
    const link = document.createElement("a");
    link.href = "https://www.ansan.go.kr/www/common/bbs/selectBbsDetail.do?bbs_code=" + view.board + "&bbs_seq=" + view.number;
    link.target = "_blank";
    link.rel = "noopener noreferrer";
    link.textContent = view.title + " · 원문 보기";
    const progress = document.createElement("p");
    progress.textContent = view.done.length + " / " + view.items.length + "항목 준비 완료";
    article.append(link, progress, candidateChecklist(link.href, view.revision, view.items));
    return article;
}
