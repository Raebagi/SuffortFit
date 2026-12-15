package com.daelim.supportfit.consultation;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;

class OllamaIntentTests {
    @Test void expiredTurnBlocksModelRequestsAndNextTurnStartsClean() {
        var maximum = java.time.Duration.ofSeconds(20);
        try (var deadline = new ModelDeadline(java.time.Duration.ZERO)) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> ModelDeadline.remaining(maximum))
                    .isInstanceOf(ProcessingTimeout.class);
        }
        assertThat(ModelDeadline.remaining(maximum)).isEqualTo(maximum);
        try (var deadline = new ModelDeadline(java.time.Duration.ofSeconds(2))) {
            assertThat(ModelDeadline.remaining(maximum)).isLessThanOrEqualTo(java.time.Duration.ofSeconds(2));
        }
    }

    @Test void onlyRecognizedStructuredOutputCanSelectTheNextQuestion() throws Exception {
        var json = JsonMapper.builder().build();
        var content = new AtomicReference<>("{\"topic\":\"HOUSING\"}");
        var received = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/api/chat", exchange -> {
            received.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
            byte[] bytes = json.writeValueAsBytes(Map.of("done",true,"message",Map.of("content",content.get())));
            exchange.sendResponseHeaders(200,bytes.length);
            try (var out = exchange.getResponseBody()) { out.write(bytes); }
        });
        server.start();
        try {
            var endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api/chat");
            var intent = new OllamaIntent(json,"test-local",endpoint);
            for (String sensitive : List.of("연락은 test@example.invalid 로 주세요", "010-0000-0000 입니다",
                    "９００１０１－１００００００", "계좌는 따로 드릴게요", "저는가나람입니다", "김가람인데요", "통장 사본 월세", "서류 원본 취업", "월세 123★456★7890",
                    "안산시 예시로 123에 살아요", "가상동 11-22번지", "101동 902호입니다",
                    "010\u200b1234\u200b5678", "주민등록번호 000000–0000000", "저는 가나람입니다. 방값이 걱정돼요")) {
                assertThat(intent.classify(sensitive)).isEqualTo(OllamaIntent.Topic.OTHER);
                assertThat(intent.question(sensitive, "공고")).isEqualTo(OllamaIntent.Question.OTHER);
                assertThat(received.get()).isNull();
            }
            var followUp = new LocalFollowUp(intent);
            String input = "매달 방값을 내기가 힘들어요";
            assertThat(followUp.next(List.of(),input,false,false)).isEqualTo(LocalFollowUp.RENT);
            var payload = json.readTree(received.get());
            assertThat(payload.path("messages").get(1).path("content").asString()).isEqualTo(input);
            assertThat(payload.path("stream").asBoolean()).isFalse();
            content.set("{\"topic\":\"HOUSING\",\"url\":\"https://example.invalid/apply\"}");
            assertThat(followUp.next(List.of(),input,false,false)).doesNotContain("example.invalid").isNotEqualTo(LocalFollowUp.RENT);
            content.set("{\"topic\":\"DOCUMENTS\"}");
            assertThat(intent.question("따로 낼 게 있나요?", "노인일자리")).isEqualTo(OllamaIntent.Question.DOCUMENTS);
            assertThat(received.get()).contains("노인일자리").doesNotContain(input);
            content.set("invalid reply");
            assertThat(followUp.next(List.of(),input,false,false)).contains("어떤 지원");
            server.stop(0);
            try (var deadline = new ModelDeadline(java.time.Duration.ofSeconds(3))) {
                assertThat(intent.classify(input)).isEqualTo(OllamaIntent.Topic.OTHER);
                assertThat(deadline.unavailable()).isTrue();
            }
            assertThat(followUp.next(List.of(),input,false,false)).contains("어떤 지원");
        } finally { server.stop(0); }
    }
}
