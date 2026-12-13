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
    private static final Pattern DEADLINE = Pattern.compile("언제|마감|기한|기간|접수 중|접수중");
    private static final Pattern DOCUMENTS = Pattern.compile("서류|준비물|증빙|챙겨|뭘 준비");
    private static final Pattern METHOD = Pattern.compile("어디|방법|신청처|어떻게|방문|온라인|신청 순서");
    private static final Pattern PERIOD_EVIDENCE = Pattern.compile("예산|마감|종료|신청기간|접수기간");
    private static final Pattern METHOD_EVIDENCE = Pattern.compile("신청|접수|방문|예약|온라인|준비");
    private static final Pattern DOCUMENT_EVIDENCE = Pattern.compile("준비|증빙|서류|인증번호");
    private static final Pattern TARGET = Pattern.compile("자격|대상|조건|혜택|지원 내용|얼마");
    private static final Pattern SHORT_FOLLOW_UP = Pattern.compile(
            "(?:그럼|그러면|그리고|그 공고|이 공고)?\\s*(?:신청|접수|제출|필요한|준비할|지원)?\\s*"
            + "(?:서류|준비물|마감|기간|기한|언제|어디|방법|조건|대상|자격|어떻게|혜택|얼마).*");
    private final OfficialNoticeCatalog catalog;

    NoticeQuestions(OfficialNoticeCatalog catalog) {
        this.catalog = catalog;
    }

    record Answer(String text, UUID versionId) {}

    Optional<Answer> answer(String input, ConsultationMessage last) {
        String text = input.strip();
        if (!isQuestion(text)) return Optional.empty();
        List<Notice> notices = catalog.notices();
        List<Notice> matches = notices.stream().filter(n -> text.startsWith("[" + n.title() + "]")).toList();
        if (matches.isEmpty() && text.startsWith("[")) {
            return Optional.of(new Answer("해당 공고를 확인할 수 없어요. 맞춤 공고에서 최신 공고를 다시 선택해주세요.", null));
        }
        if (matches.isEmpty()) {
            matches = notices.stream().filter(n -> mentions(text, n.title())).toList();
        }
        if (matches.isEmpty() && last != null && last.getRole() == ConsultationMessage.Role.ASSISTANT
                && SHORT_FOLLOW_UP.matcher(text).matches()) {
            matches = notices.stream().filter(n -> n.versionId().equals(last.getNoticeVersionId())).toList();
        }
        if (matches.size() != 1) {
            return Optional.of(new Answer("어떤 공고가 궁금하세요? 맞춤 공고에서 ‘이 공고에 질문하기’를 열거나 공고명과 함께 질문해주세요.", null));
        }
        var notice = matches.get(0);
        String question = text.replace("[" + notice.title() + "]", "").replace(notice.title(), "");
        String reply = "[" + notice.title() + "]\n" + describe(notice, question);
        if (reply.length() > 1900) reply = reply.substring(0, 1900) + "…\n전체 내용은 공고 상세에서 확인해주세요.";
        return Optional.of(new Answer(reply, notice.versionId()));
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
