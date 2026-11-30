package com.daelim.supportfit.consultation;

import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

enum HousingAnswer {
    MONTHLY_RENT("월세"), JEONSE("전세"), OWNED("자가"), OTHER("그 외 거주 형태"),
    UNKNOWN("잘 모르겠어요"), SKIPPED("건너뛰기");

    private final String label;

    HousingAnswer(String label) { this.label = label; }

    static List<String> choices(ConsultationMessage prompt) {
        if (prompt.getRole() != ConsultationMessage.Role.ASSISTANT || !LocalFollowUp.RENT.equals(prompt.getContent())) {
            return List.of();
        }
        return Arrays.stream(values()).map(answer -> answer.label).toList();
    }

    static HousingAnswer parse(String label) {
        return Arrays.stream(values()).filter(answer -> answer.label.equals(label)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT));
    }

    String state() {
        return this == UNKNOWN || this == SKIPPED ? name() : "CONFIRMED";
    }

    String jsonValue() {
        return "CONFIRMED".equals(state()) ? "\"" + name() + "\"" : null;
    }
}
