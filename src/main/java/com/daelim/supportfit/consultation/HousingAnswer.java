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

    static HousingAnswer fromChat(String input) {
        String answer = input.strip().replaceFirst("[.!。]+$", "").strip();
        return switch (answer) {
            case "월세", "월세예요", "월세에요", "월세입니다", "월세를 내요", "월세로 살아요" -> MONTHLY_RENT;
            case "전세", "전세예요", "전세에요", "전세입니다", "전세로 살아요" -> JEONSE;
            case "자가", "자가예요", "자가입니다", "자가로 살아요" -> OWNED;
            case "그 외 거주 형태" -> OTHER;
            case "모르겠어요", "잘 모르겠어요" -> UNKNOWN;
            case "건너뛰기", "건너뛸게요" -> SKIPPED;
            default -> null;
        };
    }

    String acknowledgement() {
        return ("CONFIRMED".equals(state()) ? "거주 형태를 ‘" + label + "’로 저장했어요." : "거주 형태는 미확인으로 남겨뒀어요.")
                + " 지금 확인된 정보로 맞춤 공고를 볼 수 있어요.";
    }

    String state() {
        return this == UNKNOWN || this == SKIPPED ? name() : "CONFIRMED";
    }

    String jsonValue() {
        return "CONFIRMED".equals(state()) ? "\"" + name() + "\"" : null;
    }
}
