package com.daelim.supportfit.consultation;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.text.Normalizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
class OllamaIntent {
    private static final Pattern IDENTIFYING_INPUT = Pattern.compile(
            "@|(?:[0-9][\\s().-]*){7}|주민\\s*(?:등록)?\\s*번호|계좌|연락처|전화\\s*번호|이메일|성명|이름|비밀번호|인증\\s*번호"
            + "|(?:저는|제가|나는|전)\\s+[가-힣]{2,4}(?:입니다|이라고|라고|이에요|예요)");
    enum Topic { HOUSING, EMPLOYMENT, OTHER }
    private final String model;
    private final URI endpoint;
    private final ObjectMapper json;
    private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(2)).build();

    @Autowired
    OllamaIntent(ObjectMapper json, @Value("${supportfit.ai.local-model:}") String model) {
        this(json, model, URI.create("http://127.0.0.1:11434/api/chat"));
    }

    OllamaIntent(ObjectMapper json, String model, URI endpoint) {
        this.json = json;
        this.model = model;
        this.endpoint = endpoint;
    }

    enum Question { DEADLINE, DOCUMENTS, METHOD, TARGET, OTHER }

    Topic classify(String input) {
        return classify(input, "한국어 지원 상담의 주제를 분류하세요. 주거비·임대차는 HOUSING, 구직·면접은 EMPLOYMENT, 그 외는 OTHER입니다.",
                Topic.class, Topic.OTHER);
    }

    Question question(String input, String title) {
        String instruction = "현재 공고 제목은 ‘" + title + "’입니다. 사용자의 후속 질문을 분류하세요. "
                + "신청 가능 시기나 마감은 DEADLINE, 필요한 서류나 준비물은 DOCUMENTS, "
                + "신청 방법과 접수 장소는 METHOD, 대상이나 혜택은 TARGET, 다른 제도와 잡담은 OTHER입니다.";
        try {
            return classify(input, instruction, Question.class, Question.OTHER);
        } catch (ProcessingTimeout timeout) {
            return Question.OTHER;
        }
    }

    static boolean identifying(String input) {
        return IDENTIFYING_INPUT.matcher(Normalizer.normalize(input, Normalizer.Form.NFKC)).find();
    }

    private <E extends Enum<E>> E classify(String input, String instruction, Class<E> type, E fallback) {
        if (model.isBlank() || identifying(input)) {
            return fallback;
        }
        var schema = Map.of("type", "object", "properties", Map.of("topic",
                Map.of("type", "string", "enum", type.getEnumConstants())),
                "required", List.of("topic"), "additionalProperties", false);
        var messages = List.of(Map.of("role", "system", "content", instruction),
                Map.of("role", "user", "content", input));
        try {
            var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(20)).header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("model",model,
                            "messages",messages,"stream",false,"format",schema,"options",Map.of("temperature",0,"num_predict",32))))).build();
            var response = client.send(request,HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return fallback;
            var envelope = json.readTree(response.body());
            if (!envelope.path("done").asBoolean(false)) return fallback;
            var content = json.readTree(envelope.path("message").path("content").asString(""));
            if (content == null || !content.isObject() || content.size() != 1) return fallback;
            return Enum.valueOf(type, content.path("topic").asString(""));
        } catch (java.net.http.HttpTimeoutException timeout) {
            throw new ProcessingTimeout();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return fallback;
        } catch (IOException | JacksonException | IllegalArgumentException invalid) {
            return fallback;
        }
    }
}
