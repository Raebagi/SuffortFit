package com.daelim.supportfit.consultation;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
class LocalFollowUp {
    static final String RENT = "주거 지원을 살펴보려면 거주 형태를 확인해야 해요. 현재 월세를 내고 계신가요?";
    private static final String INTEREST = "어떤 지원이 가장 궁금하신가요? 예를 들어 주거비나 취업 준비처럼 말씀해주세요.";
    private static final String EMPLOYMENT = "취업 지원을 살펴보려면 내 상담 정보에서 취업을 관심 분야로 선택해주세요.";
    private final OllamaIntent intent;
    LocalFollowUp(OllamaIntent intent) { this.intent = intent; }

    String next(List<ConsultationMessage> conversation, String input, boolean interestsSelected, boolean housingAnswered) {
        boolean askedRent = housingAnswered;
        boolean askedInterest = interestsSelected;
        for (var message : conversation) {
            if (message.getRole() != ConsultationMessage.Role.ASSISTANT) continue;
            askedRent |= RENT.equals(message.getContent());
            askedInterest |= INTEREST.equals(message.getContent()) || EMPLOYMENT.equals(message.getContent());
        }
        String text = input.strip();
        if (!askedRent && (text.contains("자취") || text.contains("주거") || text.contains("월세") || text.contains("전세"))) return RENT;
        if (!askedRent || !askedInterest) {
            var topic = intent.classify(input);
            if (!askedRent && topic == OllamaIntent.Topic.HOUSING) return RENT;
            if (!askedInterest && topic == OllamaIntent.Topic.EMPLOYMENT)
                return EMPLOYMENT;
        }
        if (!askedInterest && !text.contains("주거") && !text.contains("월세") && !text.contains("취업")) return INTEREST;
        return "어떤 공고를 더 알아볼까요? ‘면접복장 신청 방법’처럼 물어보거나 ‘청년 공고 찾아줘’처럼 검색해보세요.";
    }
}
