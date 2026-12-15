package com.daelim.supportfit.consultation;

import com.daelim.supportfit.program.OfficialNoticeCatalog;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class SupportConversationTests {
    private final ConsultationSession session = new ConsultationSession("test", "v1", Instant.now());

    private ConsultationMessage sent(String content) {
        var message = ConsultationMessage.userInput(session, content, Instant.now());
        message.markProcessed();
        return message;
    }

    @Test void keepsRolesAndSkipsFailedTurnsAndSensitiveInput() {
        var failed = sent("처리 실패");
        failed.markFailed();
        var history = List.of(sent("저는 현재 구직 중입니다"), failed, sent("제 번호는 010-1234-5678"),
                ConsultationMessage.reply(session, "직업교육은 어떠세요?", Instant.now(), null), sent("이미 수료했어요"));
        var recent = SupportConversation.recent(history);
        assertThat(recent).extracting(row -> row.get("role")).containsExactly("user", "assistant", "user");
        assertThat(recent).extracting(row -> row.get("content")).containsExactly(
                "저는 현재 구직 중입니다", "직업교육은 어떠세요?", "이미 수료했어요");
    }

    @Test void excludesDetailsFromHistoryButKeepsGeneralEligibilityQuestions() {
        var recent = SupportConversation.recent(List.of(sent("저는가나람입니다"), sent("예시로 12길 34"),
                sent("안산시에 사는 25살인데요"), sent("월세로 40만원 내고 있어요"),
                sent("아이가 30개월이에요"), sent("기준중위소득 120%예요")));
        assertThat(recent).extracting(row -> row.get("content")).containsExactly(
                "안산시에 사는 25살인데요", "월세로 40만원 내고 있어요", "아이가 30개월이에요", "기준중위소득 120%예요");
    }

    @Test void onlyConsultationKeywordsReachModelAcrossTurns() throws Exception {
        var received = new java.util.ArrayList<String>();
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            received.add(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            byte[] reply = "{\"done\":true,\"message\":{\"content\":\"{\\\"index\\\":1}\"}}".getBytes();
            exchange.sendResponseHeaders(200, reply.length);
            try (var out = exchange.getResponseBody()) { out.write(reply); }
        });
        server.start();
        try {
            var bot = new SupportConversation("test", JsonMapper.builder().build(), mock(OfficialNoticeCatalog.class),
                    java.net.URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api/chat"));
            var profile = new ChatAgeProfile.Summary(new ChatAgeProfile.View(0, null, null, null, null, null),
                    null, List.of(), null, Instant.now().plusSeconds(600));
            var history = List.of(sent("독고가람 구직"), sent("계좌 123-456-7890"), sent("서류 원본 비밀내용"));
            for (String input : List.of("주민번호 900101-1111111", "통장 사본 구직", "독고가람", "월세 123★456★7890"))
                assertThat(bot.reply(history, input, profile)).isEmpty();
            assertThat(received).isEmpty();
            assertThat(bot.reply(history, "남궁가람 취업 준비", profile)).isPresent();
            assertThat(received).singleElement().asString().contains("구직", "취업 준비")
                    .doesNotContain("독고가람", "남궁가람", "123-456", "비밀내용");
        } finally { server.stop(0); }
    }

    @Test void recentContextHasBoundedSize() {
        var history = new ArrayList<ConsultationMessage>();
        for (int i = 0; i < 30; i++) history.add(sent("질문 " + i));
        assertThat(SupportConversation.recent(history)).hasSize(12);
        history.add(sent("가".repeat(2000)));
        assertThat(SupportConversation.recent(history).get(11).get("content")).hasSize(600);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SUPPORTFIT_TEST_CONVERSATION_MODEL", matches = ".+")
    void realModelRecallsEarlierUserStatement() throws Exception {
        var bot = new SupportConversation(System.getenv("SUPPORTFIT_TEST_CONVERSATION_MODEL"),
                JsonMapper.builder().build(), mock(OfficialNoticeCatalog.class));
        var profile = new ChatAgeProfile.Summary(new ChatAgeProfile.View(0, null, null, null, null, null),
                null, List.of(), null, Instant.now().plusSeconds(600));
        var reply = bot.reply(List.of(sent("요즘 제과제빵을 배우고 있어요.")),
                "내가 아까 뭘 배우고 있다고 했어?", profile);
        assertThat(reply).hasValueSatisfying(answer -> assertThat(answer).contains("제빵"));
    }
}
