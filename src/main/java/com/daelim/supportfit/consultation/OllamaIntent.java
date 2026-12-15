package com.daelim.supportfit.consultation;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;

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
    private static final Pattern INVISIBLE = Pattern.compile("\\p{Cf}");
    private static final Pattern IDENTIFYING_INPUT = Pattern.compile(
            "(?:서류|증명서|등본|신분증|통장|계약서)\\s*(?:원본|사본|사진|스캔)|(?:원본|사본)\\s*[:：]|(?:\\p{Nd}[^\\p{L}\\p{Nd}]*+){7}"
            + "|@|(?:[0-9][\\s()./·‐‑–—-]*){7}|주민\\s*(?:등록)?\\s*번호|계좌|연락처|전화\\s*번호|이메일|성명|이름|비밀번호|인증\\s*번호"
            + "|(?:저는|제가|나는|전)\\s*[가-힣]{2,4}(?:입니다|이라고|라고|이에요|예요)"
            + "|(?:^|[\\s,])(?:김|이|박|최|정|강|조|윤|장|임|한|오|서|신|권|황|안|송|전|홍)\\s*[가-힣]{1,2}(?:입니다|이라고|라고|이에요|예요|인데요)"
            + "|(?:도로명|상세|거주지|집)\\s*주소|주소\\s*[:：]"
            + "|[가-힣0-9]{2,30}(?:대로|로|길)\\s*\\d{1,5}(?!\\d)(?!\\s*(?:세|살|년|개월|명|인|%|만원|원))"
            + "|[가-힣]{1,15}(?:동|읍|면|리)\\s*\\d{1,5}(?:-\\d{1,5}|\\s*번지)"
            + "|\\d{1,4}\\s*동\\s*\\d{1,5}\\s*호");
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
            ModelDeadline.markUnavailable();
            return Question.OTHER;
        }
    }

    static boolean identifying(String input) {
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFKC);
        String visible = INVISIBLE.matcher(normalized).replaceAll("");
        return IDENTIFYING_INPUT.matcher(visible).find();
    }

    private <E extends Enum<E>> E classify(String input, String instruction, Class<E> type, E fallback) {
        input = ModelInput.keywords(input);
        if (model.isBlank() || input.isBlank()) {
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
            var response = ModelDeadline.send(client, request);
            if (response.statusCode() != 200) return fallback;
            var envelope = json.readTree(response.body());
            if (envelope == null || !envelope.path("done").asBoolean(false)) {
                ModelDeadline.markUnavailable();
                return fallback;
            }
            var content = json.readTree(envelope.path("message").path("content").asString(""));
            if (content == null || !content.isObject() || content.size() != 1) {
                ModelDeadline.markUnavailable();
                return fallback;
            }
            return Enum.valueOf(type, content.path("topic").asString(""));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return fallback;
        } catch (IOException | JacksonException | IllegalArgumentException invalid) {
            ModelDeadline.markUnavailable();
            return fallback;
        }
    }
}
