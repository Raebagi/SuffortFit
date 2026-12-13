package com.daelim.supportfit.consultation;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** A snapshot belongs to one assistant reply and expires with the conversation. */
record GuidedState(String title, String url, String revision, Map<String, String> answers, String pending) {
    GuidedState { answers = Map.copyOf(answers); }

    List<String> choices() {
        return pending == null ? List.of("신청 기간은요?", "신청 방법은요?", "다시 확인하기")
                : List.of("네", "아니요", "잘 모르겠어요", "건너뛰기");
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
