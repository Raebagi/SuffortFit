package com.daelim.supportfit.consultation;

import com.daelim.supportfit.program.OfficialNoticeCatalog;
import com.daelim.supportfit.program.OfficialNoticeCatalog.Notice;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
class NoticeQuestions {
    private static final Pattern DEADLINE = Pattern.compile("끝났|남았|지금도|언제|마감|기한|기간|접수 중|접수중");
    private static final Pattern DOCUMENTS = Pattern.compile("가져가|서류|준비물|증빙|챙겨|뭘 준비");
    private static final Pattern METHOD = Pattern.compile("어디|방법|신청처|어떻게|방문|온라인|신청 순서");
    private static final Pattern PERIOD_EVIDENCE = Pattern.compile("예산|마감|종료|신청기간|접수기간");
    private static final Pattern METHOD_EVIDENCE = Pattern.compile("신청|접수|방문|예약|온라인|준비");
    private static final Pattern DOCUMENT_EVIDENCE = Pattern.compile("준비|증빙|서류|인증번호");
    private static final Pattern TARGET = Pattern.compile("저도 가능|나도 가능|자격|대상|조건|혜택|지원 내용|얼마");
    private static final String CLARIFY = "어떤 공고가 궁금하세요?";
    private static final String NEXT = "이 공고에 대해";
    private static final Pattern FOLLOW_UP = Pattern.compile(
            "^(그럼|그러면|그리고|혹시|근데|그거|이거|그건|이건|그 공고|이 공고|저도|나도|지금|아직|신청|접수|제출|필요|준비|지원|뭘|뭐|서류|마감|기한|기간|언제|어디|방법|조건|대상|자격|어떻게|혜택|얼마|방문|온라인|증빙|챙겨|가져|직접|끝|가능)");
    private final OfficialNoticeCatalog catalog;
    private final AnsanChatSearch search;
    private final OllamaIntent intent;

    NoticeQuestions(OfficialNoticeCatalog catalog, OllamaIntent intent, AnsanChatSearch search) {
        this.search = search;
        this.catalog = catalog;
        this.intent = intent;
    }

    record Answer(String text, UUID versionId) {}

    Optional<Answer> answer(String input, List<ConsultationMessage> history) {
        String text = input.strip();
        var last = history.isEmpty() ? null : history.get(history.size() - 1);
        var results = search.answer(text, last);
        if (results.isPresent()) return results.map(answer -> new Answer(answer, null));
        boolean pending = last != null && last.getRole() == ConsultationMessage.Role.ASSISTANT
                && last.getContent().startsWith(CLARIFY);
        var notices = catalog.notices();
        if (text.matches(".*다른\\s*(공고|지원|제도).*")) return clarify(notices);
        List<Notice> matches = notices.stream().filter(n -> text.startsWith("[" + n.title() + "]")).toList();
        if (matches.isEmpty() && text.startsWith("[")) {
            return Optional.of(new Answer("해당 공고를 확인할 수 없어요. 맞춤 공고에서 최신 공고를 다시 선택해주세요.", null));
        }
        if (matches.isEmpty()) matches = notices.stream().filter(n -> mentions(text, n.title())).toList();
        String question = text;
        if (matches.size() > 1) return clarify(matches);
        if (matches.isEmpty()) {
            UUID current = currentNotice(history);
            if (current != null && text.matches("(고마워|감사|알겠|네|응|좋아|오케이|ㅇㅋ)[요습니다.!~ ]*")) {
                return Optional.of(new Answer("더 궁금한 점이 있으면 아래에서 골라주세요. 다른 공고 이름을 말씀하셔도 돼요.", current));
            }
            if (current == null || !FOLLOW_UP.matcher(text).find()) {
                return isQuestion(text) ? clarify(notices) : Optional.empty();
            }
            var selected = notices.stream().filter(n -> n.versionId().equals(current)).findFirst();
            if (selected.isEmpty()) return clarify(notices);
            matches = List.of(selected.get());
            if (!isQuestion(text)) {
                question = switch (intent.question(text, selected.get().title())) {
                    case DEADLINE -> "마감";
                    case DOCUMENTS -> "서류";
                    case METHOD -> "방법";
                    case TARGET -> "자격";
                    case OTHER -> "";
                };
                if (question.isEmpty()) return Optional.of(new Answer(NEXT + " 마감일, 준비 서류, 신청 방법, 지원 대상을 물어보세요.", current));
            }
        } else if (pending && (!isQuestion(text) || text.endsWith("]")) && history.size() >= 2) {
            question = history.get(history.size() - 2).getContent();
        } else if (!isQuestion(text) && !text.matches(".*(노인\\s*일자리|면접\\s*(복장|정장)|자립생활|정착금|알려|궁금|설명|상세).*")
                && !text.startsWith("[")) {
            return Optional.empty();
        }
        var notice = matches.get(0);
        question = question.replace("[" + notice.title() + "]", "").replace(notice.title(), "");
        if (!isQuestion(question)) question = "지원 대상";
        String reply = "[" + notice.title() + "]\n" + describe(notice, question);
        if (reply.length() > 1900) reply = reply.substring(0, 1900) + "…\n전체 내용은 공고 상세에서 확인해주세요.";
        return Optional.of(new Answer(reply, notice.versionId()));
    }

    private UUID currentNotice(List<ConsultationMessage> history) {
        for (int i = history.size() - 1; i >= Math.max(0, history.size() - 10); i--) {
            var message = history.get(i);
            if (message.getRole() != ConsultationMessage.Role.ASSISTANT) continue;
            if (message.getNoticeVersionId() != null) return message.getNoticeVersionId();
            if (message.getContent().startsWith(CLARIFY) || message.getContent().startsWith(AnsanChatSearch.HEADING) || message.getContent().equals(LocalFollowUp.RENT)) break;
        }
        return null;
    }

    private Optional<Answer> clarify(List<Notice> notices) {
        String choices = notices.stream().map(Notice::title).limit(6).collect(Collectors.joining("\n· "));
        return Optional.of(new Answer(CLARIFY + " 이름만 알려주셔도 돼요.\n· " + choices, null));
    }

    private boolean isQuestion(String text) {
        return DEADLINE.matcher(text).find() || DOCUMENTS.matcher(text).find()
                || METHOD.matcher(text).find() || TARGET.matcher(text).find();
    }

    private boolean mentions(String text, String title) {
        String compact = text.replace(" ", "");
        if (compact.contains(title.replace(" ", ""))) return true;
        for (String keyword : List.of("월세", "면접", "노인일자리", "어촌", "정착금", "자립생활")) {
            if (compact.contains(keyword) && title.replace(" ", "").contains(keyword)) return true;
        }
        return false;
    }

    private String describe(Notice notice, String question) {
        StringBuilder body = new StringBuilder(notice.status());
        if (notice.periodCheckResult() != null && !"MATCHED".equals(notice.periodCheckResult())) {
            body.append(" · 원문에서 최신 신청 기간을 확인해주세요.");
        } else if (notice.start() != null || notice.end() != null) {
            body.append(" · ").append(notice.start() == null ? "시작일 확인 필요" : notice.start())
                    .append(" ~ ").append(notice.end() == null ? "종료일 미정" : notice.end());
        }
        boolean documents = DOCUMENTS.matcher(question).find();
        boolean method = METHOD.matcher(question).find();
        boolean target = TARGET.matcher(question).find();
        boolean deadline = DEADLINE.matcher(question).find();
        if (documents || method || target || deadline) {
            var detail = catalog.detail(notice.versionId());
            if (documents) {
                body.append("\n준비 서류 · ").append(detail.documents().isEmpty()
                        ? "제출 서류 목록은 공식 원문에서 확인해주세요." : String.join(", ", detail.documents()));
                for (String note : detail.documentNotes()) body.append("\n").append(note);
            }
            if (method && !detail.steps().isEmpty()) {
                body.append("\n").append(detail.steps().stream()
                        .map(step -> step.description() == null ? step.title() : step.description())
                        .collect(Collectors.joining("\n")));
            }
            for (String evidence : detail.evidence()) {
                if (target || (method && detail.steps().isEmpty() && METHOD_EVIDENCE.matcher(evidence).find())
                        || (deadline && PERIOD_EVIDENCE.matcher(evidence).find())
                        || (documents && detail.documents().isEmpty() && DOCUMENT_EVIDENCE.matcher(evidence).find())) {
                    body.append("\n").append(evidence);
                }
            }
            if (deadline && !method) {
                detail.steps().stream().map(OfficialNoticeCatalog.Step::description)
                        .filter(note -> note != null && PERIOD_EVIDENCE.matcher(note).find())
                        .forEach(note -> body.append("\n").append(note));
            }
        }
        return body.append("\n출처 · ").append(notice.agency()).toString();
    }
}
