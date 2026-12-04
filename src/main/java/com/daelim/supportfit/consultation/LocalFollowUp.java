package com.daelim.supportfit.consultation;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
class LocalFollowUp {
    private static final String AGE = "말씀하신 나이는 만 나이인가요? 모르면 건너뛰셔도 돼요.";
    static final String RENT = "주거 지원을 살펴보려면 거주 형태를 확인해야 해요. 현재 월세를 내고 계신가요?";
    private static final String INTEREST = "어떤 지원이 가장 궁금하신가요? 예를 들어 주거비나 취업 준비처럼 말씀해주세요.";
    private static final String EMPLOYMENT = "취업 지원을 살펴보려면 내 상담 정보에서 취업을 관심 분야로 선택해주세요.";
    private static final Pattern AGE_NUMBER = Pattern.compile("[0-9]{1,3}\\s*(살|세)");
    private static final Pattern EXPLICIT_AGE = Pattern.compile("만\\s*[0-9]{1,3}\\s*(살|세)");

    private final OllamaIntent intent;
    LocalFollowUp(OllamaIntent intent) { this.intent = intent; }

    String next(List<ConsultationMessage> conversation, String input, boolean interestsSelected, boolean housingAnswered) {
        boolean askedAge = false, askedRent = housingAnswered, askedInterest = interestsSelected;
        StringBuilder userText = new StringBuilder();
        for (var message : conversation) {
            if (message.getRole() == ConsultationMessage.Role.USER) {
                userText.append(message.getContent()).append('\n');
            } else {
                askedAge |= AGE.equals(message.getContent());
                askedRent |= RENT.equals(message.getContent());
                askedInterest |= INTEREST.equals(message.getContent()) || EMPLOYMENT.equals(message.getContent());
            }
        }
        String text = userText.append(input).toString();
        if (!askedAge && AGE_NUMBER.matcher(text).find() && !EXPLICIT_AGE.matcher(text).find()) return AGE;
        if (!askedRent && (text.contains("자취") || text.contains("주거") || text.contains("월세") || text.contains("전세"))) return RENT;
        if (!askedRent || !askedInterest) {
            var topic = intent.classify(input);
            if (!askedRent && topic == OllamaIntent.Topic.HOUSING) return RENT;
            if (!askedInterest && topic == OllamaIntent.Topic.EMPLOYMENT)
                return EMPLOYMENT;
        }
        if (!askedInterest && !text.contains("주거") && !text.contains("월세") && !text.contains("취업")) return INTEREST;
        return "말씀해주신 내용을 대화에 남겼어요. 현재는 여기까지 확인할 수 있어요.";
    }
}
