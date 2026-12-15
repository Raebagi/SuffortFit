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
