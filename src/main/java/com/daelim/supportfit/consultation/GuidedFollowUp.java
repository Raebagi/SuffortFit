package com.daelim.supportfit.consultation;

import com.daelim.supportfit.program.AnsanEligibility.Condition;
import com.daelim.supportfit.program.AnsanNoticeIndex;
import com.daelim.supportfit.program.AnsanNoticeIndex.Result;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
class GuidedFollowUp {
    record Reply(String text, GuidedState state) {}
    private record Question(String key, String field, String label, String prompt) {}
    private static final Pattern START = Pattern.compile("^\\[(.+)] 내 조건 확인해줘$");
    private static final Pattern MONTHS = Pattern.compile("(?:아이(?:가|는)?|아기(?:가|는)?)?(\\d{1,3})개월(?:이에요|이야|입니다|됐어요)?");
    private static final Pattern CHILD_IN_TEXT = Pattern.compile("(?:아이|아기|자녀)(?:가|는)?(?:지금|현재)?(\\d{1,3})개월(?:인데|이고|이에요|입니다|이야|됐어요|됐는데)");
    private static final Pattern RANGE = Pattern.compile("(\\d+)\\s*개월\\s*[~～˜∼–-]\\s*(\\d+)\\s*개월");
    private final AnsanNoticeIndex index;

    GuidedFollowUp(AnsanNoticeIndex index) { this.index = index; }

    Reply answer(String input, List<ConsultationMessage> history, ChatAgeProfile.Summary profile) {
        String text = input.strip();
        String shortText = text.replaceAll("[\\s.!~。]", "");
        var start = START.matcher(text);
        var last = history.isEmpty() ? null : history.get(history.size() - 1).guided();
        String title = start.matches() ? start.group(1) : null;
        boolean resume = shortText.matches("이어서|계속확인|이어서확인|이어서해줘|계속할게요");
        if (resume) last = latest(history, null);
        if (title == null && !text.startsWith("[") && !shortText.matches(".*(공고찾아|공고검색|공고보여).*")) {
            for (String name : List.of("보증료", "청년신체건강", "탄소중립 전문가", "아이키움", "가족돌봄수당", "영구임대주택", "행정체험연수")) {
                if (shortText.contains(name.replace(" ", ""))) {
                    var hits = index.search(name, null, 1, 2, true);
                    if (hits.total() == 1) title = hits.results().get(0).title();
                    break;
                }
            }
        }
        if (title == null && !text.startsWith("[") && shortText.matches(".{2,30}(?:신청가능해요|받을수있나요|받을수있어|조건확인해줘|신청할수있나요)[?？]?")) {
            String keyword = shortText.replaceFirst("(?:신청가능해요|받을수있나요|받을수있어|조건확인해줘|신청할수있나요)[?？]?$", "");
            if (keyword.length() >= 2) {
                var hits = index.search(keyword, null, 1, 2, true);
                if (hits.total() == 1 && !hits.results().get(0).conditions().isEmpty()) title = hits.results().get(0).title();
            }
        }
        boolean opening = title != null;
        if (!opening && last == null) return null;
        if (!opening && (text.startsWith("[") || shortText.matches(".*(다른공고|다른지원|찾아줘|검색|면접|월세|노인일자리|공고보여).*"))) return null;
        if (shortText.matches("그만|그만할래요|그만할게|중단|취소")) {
            return new Reply("여기서 멈출게요. 나중에 ‘이어서 확인’이라고 말씀해주세요.", null);
        }
        String selectedTitle = opening ? title : last.title();
        var result = index.candidateByTitle(selectedTitle);
        if (result.isEmpty()) return new Reply("공고가 변경됐어요. 안산 공고 검색에서 다시 선택해주세요.", null);
        var notice = result.get();
        if (opening) last = latest(history, notice.url());
        String revision = notice.checkedAt().toString();
        boolean same = last != null && last.url().equals(notice.url()) && last.revision().equals(revision);
        boolean restart = shortText.equals("다시확인하기") || shortText.equals("다시할래요");
        Map<String, String> answers = new LinkedHashMap<>();
        if (same && !restart) answers.putAll(last.answers());
        var questions = questions(notice, profile);
        if (same && !opening) {
            String editField = last.editField(text);
            if (editField != null) {
                var target = questions.stream().filter(q -> q.field().equals(editField)).findFirst();
                if (target.isEmpty()) return new Reply("현재 상담 정보에서는 이 질문이 필요하지 않아요.", last);
                return new Reply("이 항목만 다시 확인할게요.\n" + target.get().prompt(),
                        new GuidedState(selectedTitle, notice.url(), revision, answers, target.get().key()));
            }
        }
        String intro = opening || !same || restart || resume ? "‘" + selectedTitle + "’ 조건을 살펴볼게요.\n" : "";
        if (opening && !start.matches()) {
            var child = CHILD_IN_TEXT.matcher(shortText);
            var question = questions.stream().filter(q -> q.field().equals("CHILD_MONTHS")).findFirst();
            if (question.isPresent() && child.find()) {
                String months = child.group(1);
                if (!child.find()) {
                    String value = parse(months + "개월", question.get());
                    if (value != null) {
                        answers.put("CHILD_MONTHS", value);
                        compareRelated(questions, question.get(), months + "개월", answers);
                        intro += "말씀하신 " + months + "개월을 공고의 아동 월령과 비교했어요.\n";
                    }
                }
            }
        }
        boolean answered = false;
        String detail = start.matches() ? null : detail(notice, text);
        if (detail != null && same && !opening && last.pending() == null) return new Reply(detail, last);
        if (detail != null) intro += detail + "\n\n";
        else if (same && !opening && shortText.matches("(고마워|감사|알겠|고맙)[요습니다어!]*")) {
            if (last.pending() == null) return new Reply("도움이 됐다니 다행이에요. 다른 공고도 궁금하면 이름을 알려주세요.", last);
            intro = "천만에요. 남은 질문을 이어갈게요.\n";
        }
        else if (!opening && same && !restart && !resume) {
            if (last.pending() == null && !shortText.matches(".*(결과|조건|정리|가능|대상|요약).*")) return null;
            String pendingKey = last.pending();
            var pending = questions.stream().filter(q -> q.key().equals(pendingKey)).findFirst();
            if (pending.isPresent()) {
                var question = pending.get();
                String answer = text.replaceAll("\\s+", "").replaceFirst("[.!。]+$", "");
                String value = parse(answer, question);
                if (value == null) {
                    if (shortText.matches(".*(년생|살이에요|이사했어요).*")) return null;
                    intro = shortText.contains("왜") ? "공고에 ‘" + question.label() + "’ 조건이 있어서 여쭤봤어요. 답하기 어려우면 건너뛰어도 돼요.\n"
                            : "답을 확실히 이해하지 못했어요. 아래에서 고르거나 건너뛸 수 있어요.\n";
                } else {
                    answered = true;
                    if (answers.containsKey(question.key())) {
                        // A corrected number can change every threshold for this field.
                        questions.stream().filter(q -> q.field().equals(question.field()))
                                .forEach(q -> answers.remove(q.key()));
                    }
                    answers.put(question.key(), value);
                    compareRelated(questions, question, answer, answers);
                    intro = switch (value) {
                        case "일치" -> "말씀하신 내용은 이 조건에 맞아요.\n";
                        case "불일치" -> "이 조건은 맞지 않는다고 하셨네요.\n";
                        default -> "이 부분은 미확인으로 남길게요.\n";
                    };
                }
            }
        }
        if (same && (!opening || start.matches()) && !restart && last.pending() != null && last.answers().containsKey(last.pending())
                && !answered) {
            String pendingKeyForEdit = last.pending();
            var editing = questions.stream().filter(q -> q.key().equals(pendingKeyForEdit)).findFirst();
            if (editing.isPresent()) return new Reply(intro + editing.get().prompt(), last);
        }
        boolean multiple = questions.stream().map(Question::field).distinct().count() < questions.size();
        boolean mismatch = answers.containsValue("불일치");
        var next = questions.stream().filter(q -> (multiple || !mismatch) && !answers.containsKey(q.key())).findFirst();
        var state = new GuidedState(selectedTitle, notice.url(), revision, answers, next.map(Question::key).orElse(null));
        if (next.isPresent()) {
            String bridge = detail != null && !opening ? "그럼 이어서 확인할게요. " : "";
            return new Reply(intro + bridge + next.get().prompt(), state);
        }
        StringBuilder summary = new StringBuilder(intro);
        if (!questions.isEmpty()) {
            summary.append("지금까지 답해주신 내용을 정리했어요.");
            for (var q : questions) if (answers.containsKey(q.key())) summary.append("\n· ").append(q.label()).append(" — ").append(answers.get(q.key()));
        } else {
            summary.append("지금 추가로 여쭤볼 조건은 없어요.");
        }
        if (multiple) summary.append("\n대상 유형별로 기준이 다를 수 있어요. 원문에서 본인에게 적용되는 조건을 확인해주세요.");
        else if (mismatch) summary.append("\n맞지 않는 조건이 있어 추가 질문은 멈췄어요. 예외가 있는지 원문에서 확인해보세요.");
        else summary.append("\n접수 기간과 남은 요건은 아래 원문에서 확인해주세요.");
        return new Reply(summary.toString(), state);
    }

    private GuidedState latest(List<ConsultationMessage> history, String url) {
        for (int i = history.size() - 1; i >= 0; i--) {
            var state = history.get(i).guided();
            if (state != null && (url == null || state.url().equals(url))) return state;
        }
        return null;
    }

    private List<Question> questions(Result notice, ChatAgeProfile.Summary profile) {
        var questions = new LinkedHashMap<String, Question>();
        for (Condition c : notice.conditions()) {
            String term = c.expression();
            String prompt = switch (c.field()) {
                case CHILD_MONTHS -> "아이가 지금 " + term.replaceFirst("아동$|영유아$|유아$|영아$|자녀$", "").strip() + " 사이인가요? 개월 수로 답해도 돼요.";
                case MEDIAN_INCOME -> "가구 소득이 ‘" + term + "’에 해당하나요? 중위소득 비율(예: 120%)로 답해도 돼요.";
                case HOUSEHOLD_SIZE -> "공고 조건은 " + term + "입니다. 몇 인 가구인가요? (예: 3인 가구)";
                case RESIDENCE -> term.contains("주민등록")
                        ? "거주지와 주민등록지는 다를 수 있어요. 공고 기준일에 안산시에 주민등록이 되어 있었나요?"
                        : profile.region() != null && "CONFIRMED".equals(profile.region().state()) ? null
                        : "공고 기준일에 안산시에 거주하셨나요?";
                case HOUSING -> "이 공고는 ‘" + term + "’ 여부를 확인해요. 이 조건에 해당하시나요?";
                case EMPLOYMENT -> "현재 ‘" + term + "’에 해당하시나요?";
                case AGE -> null;
            };
            if (prompt == null) continue;
            String field = c.field().name();
            String identity = field + ":" + term.replaceAll("\\s+", "").replace('％', '%');
            // Keep the original first key so saved conversations can resume.
            String key = questions.values().stream().anyMatch(q -> q.field().equals(field)) ? identity : field;
            questions.putIfAbsent(identity, new Question(key, field, term, prompt));
        }
        return List.copyOf(questions.values());
    }

    private static final Pattern INCOME_REPLY = Pattern.compile(
            "(?:(?:기준)?중위소득(?:은|이)?)?(\\d{1,3}(?:\\.\\d+)?)(?:[%％]|퍼센트)(?:예요|에요|입니다|야)?");
    private static final Pattern SIZE_REPLY = Pattern.compile(
            "(?:가구원(?:수)?(?:는|은|이)?)?([1-9]\\d?)(?:인(?:가구)?|명)(?:이에요|예요|입니다|이야)?");
    private static final Pattern LIMIT = Pattern.compile("(\\d+(?:\\.\\d+)?)[%％인명](이상|초과|이하|미만)");

    private void compareRelated(List<Question> questions, Question current, String answer, Map<String, String> answers) {
        if (!MONTHS.matcher(answer).matches() && !INCOME_REPLY.matcher(answer).matches()
                && !SIZE_REPLY.matcher(answer).matches()) return;
        for (var other : questions) {
            if (!other.field().equals(current.field()) || answers.containsKey(other.key())) continue;
            String result = parse(answer, other);
            if (result != null) answers.put(other.key(), result);
        }
    }

    private String compareLimit(String text, Question question, Pattern format) {
        var answer = format.matcher(text);
        var limit = LIMIT.matcher(question.label().replaceAll("\\s+", ""));
        if (!answer.matches() || !limit.find()) return null;
        int comparison = new java.math.BigDecimal(answer.group(1)).compareTo(new java.math.BigDecimal(limit.group(1)));
        boolean fits = switch (limit.group(2)) {
            case "이상" -> comparison >= 0;
            case "초과" -> comparison > 0;
            case "이하" -> comparison <= 0;
            case "미만" -> comparison < 0;
            default -> throw new IllegalStateException();
        };
        return fits ? "일치" : "불일치";
    }

    private String parse(String text, Question q) {
        if (q.field().equals("MEDIAN_INCOME") && text.matches(".*[%％].*|.*퍼센트.*"))
            return compareLimit(text, q, INCOME_REPLY);
        if (q.field().equals("HOUSEHOLD_SIZE") && text.matches(".*\\d.*"))
            return compareLimit(text, q, SIZE_REPLY);
        text = text.replace("~", "");
        if (text.matches("네|네맞아요|응맞아|예맞습니다|해당됩니다|해당해|맞아용|넵|예|응|맞아|맞아요|맞습니다|해당해요|해당돼요|그렇습니다|그럼요")) return "일치";
        if (text.matches("아니|아니요|아뇨|아니에요|아닙니다|안맞아요|해당안돼요|해당하지않아요")) return "불일치";
        if (text.matches("건너뛰기|건너뛸게요|넘어가|패스|몰라|몰라요|잘모르겠어|그건잘모르겠어요|잘모르겠어요|모르겠어요|모르겠어|건너뛰어줘|모름")) return "미확인";
        if (q.field().equals("RESIDENCE") && q.label().contains("주민등록")) {
            if (text.matches("(네|응)?(주민등록도|주민등록은|주소지도|주소지는)?안산(시)?(이에요|이야|입니다|에있어요|으로되어있어요)")) return "일치";
        }
        if (q.field().equals("HOUSING") && text.matches("무주택세대구성원(이에요|입니다|이야)") && q.label().replace(" ", "").equals("무주택세대구성원")) return "일치";
        if (q.field().equals("CHILD_MONTHS")) {
            var age = MONTHS.matcher(text);
            var range = RANGE.matcher(q.label());
            if (age.matches() && range.find()) {
                int months = Integer.parseInt(age.group(1));
                return months >= Integer.parseInt(range.group(1)) && months <= Integer.parseInt(range.group(2))
                        ? "일치" : "불일치";
            }
        }
        return null;
    }

    private String detail(Result notice, String text) {
        if (text.matches(".*(서류|준비물|뭘\\s*준비|뭐\\s*준비|챙겨|가져가).*")) {
            if (notice.documents().isEmpty()) return "본문에서 구체적인 준비 서류를 확인하지 못했어요. 원문과 첨부파일을 확인해주세요.";
            var reply = new StringBuilder("공고 본문에 나온 준비 서류예요.");
            for (var item : notice.documents()) {
                if (reply.length() + item.length() > 950) {
                    reply.append("\n나머지는 공고 원문에서 확인해주세요.");
                    break;
                }
                reply.append("\n· ").append(item);
            }
            return reply.append("\n해당자만 내는 서류와 발급 기준은 원문에서 확인해주세요.").toString();
        }
        String topic;
        if (text.matches(".*(언제|마감|기한|기간).*")) topic = "(신청|접수|모집)기간";
        else if (text.matches(".*(방법|어떻게|어디).*")) topic = "(신청|접수)방법";
        else return null;
        return notice.evidence().lines().filter(line -> line.replaceAll("\\s+", "").matches(".*(" + topic + ").*"))
                .findFirst().orElse("확인한 본문에는 그 내용이 없어요. 아래 공고 원문을 참고해주세요.");
    }
}
