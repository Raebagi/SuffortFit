package com.daelim.supportfit.consultation;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** A snapshot belongs to one assistant reply and expires with the conversation. */
record GuidedState(String title, String url, String revision, Map<String, String> answers, String pending) {
    GuidedState { answers = Map.copyOf(answers); }

    private static final Map<String, String> EDIT_LABELS = Map.of(
            "CHILD_MONTHS", "아동 월령 수정", "MEDIAN_INCOME", "소득 답변 수정",
            "HOUSEHOLD_SIZE", "가구원 수 수정", "RESIDENCE", "거주 조건 수정",
            "HOUSING", "주택 조건 수정", "EMPLOYMENT", "취업 상태 수정");

    String editField(String input) {
        return EDIT_LABELS.entrySet().stream()
                .filter(entry -> answers.containsKey(entry.getKey()) && entry.getValue().equals(input))
                .map(Map.Entry::getKey).findFirst().orElse(null);
    }

    List<String> choices() {
        var options = new java.util.ArrayList<>(pending == null
                ? List.of("신청 기간은요?", "신청 방법은요?", "다시 확인하기")
                : List.of("네", "아니요", "잘 모르겠어요", "건너뛰기"));
        if (pending != null && answers.containsKey(pending)) {
            options.add("신청 기간은요?");
            options.add("신청 방법은요?");
        }
        EDIT_LABELS.keySet().stream().sorted().filter(answers::containsKey)
                .filter(field -> !field.equals(pending)).map(EDIT_LABELS::get).forEach(options::add);
        return List.copyOf(options);
    }
    @Converter
    public static class Codec implements AttributeConverter<GuidedState, String> {
        private static final JsonMapper JSON = JsonMapper.builder().build();
        public String convertToDatabaseColumn(GuidedState state) {
            return state == null ? null : JSON.writeValueAsString(state);
        }
        public GuidedState convertToEntityAttribute(String data) {
            return data == null ? null : JSON.readValue(data, GuidedState.class);
        }
    }
}
