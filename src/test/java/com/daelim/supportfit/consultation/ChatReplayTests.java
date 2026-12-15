package com.daelim.supportfit.consultation;

import java.util.UUID;
import com.daelim.supportfit.api.error.RateLimitExceeded;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {"supportfit.privacy-version=test","supportfit.chat.max-sends-per-minute=2"})
class ChatReplayTests {
    @Autowired RegionProfile regions;
    @Autowired ChatAgeProfile onboardingAge;
    @Autowired ChatTurnService turns;
    @Autowired ConsultationSessionService sessions;
    @Autowired JdbcTemplate jdbc;
    @org.springframework.test.context.bean.override.mockito.MockitoBean OllamaIntent intent;

    @Test
    void modelFailureIsVisibleOnReplayAndDoesNotLeakToNextTurn() {
        var session = sessions.create(true, "test");
        var id = session.sessionId();
        var token = session.sessionToken();
        regions.update(id, token, session.profileVersion(), RegionProfile.Region.ANSAN);
        onboardingAge.review(id, token, new ChatAgeProfile.Review(session.profileVersion() + 1, null, null, null));
        String input = "도움이 필요해요";
        org.mockito.Mockito.when(intent.classify(input)).thenAnswer(call -> {
            ModelDeadline.markUnavailable();
            return OllamaIntent.Topic.OTHER;
        });
        var key = UUID.randomUUID();
        var first = turns.send(id, token, input, null, key);
        assertThat(ChatController.Entry.from(first.reply()).modelUnavailable()).isTrue();
        var replay = turns.send(id, token, input, null, key);
        assertThat(replay.reply().getId()).isEqualTo(first.reply().getId());
        assertThat(ChatController.Entry.from(replay.reply()).modelUnavailable()).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from message where session_id=?", Integer.class, id)).isEqualTo(2);
        assertThat(turns.send(id, token, "아이키움 공고 찾아줘").reply().modelUnavailable()).isFalse();
    }
    @Test
    void timeoutResumesTheSavedMessageAndReplaysItsReply() {
        var session = sessions.create(true, "test");
        var id = session.sessionId();
        regions.update(id, session.sessionToken(), session.profileVersion(), RegionProfile.Region.ANSAN);
        onboardingAge.review(id, session.sessionToken(), new ChatAgeProfile.Review(session.profileVersion() + 1, null, null, null));
        var token = session.sessionToken();
        var key = UUID.randomUUID();
        String input = "도움이 필요해요";
        org.mockito.Mockito.when(intent.classify(input)).thenThrow(new ProcessingTimeout()).thenReturn(OllamaIntent.Topic.HOUSING);
        assertThatThrownBy(() -> turns.send(id, token, input, null, key)).isInstanceOf(ProcessingTimeout.class);
        UUID saved = jdbc.queryForObject("select id from message where session_id=? and processing_status='FAILED'", UUID.class, id);
        assertThatThrownBy(() -> turns.send(id, token, "다른 내용", null, key)).isInstanceOf(ResponseStatusException.class);
        var resumed = turns.send(id, token, input, null, key);
        assertThat(resumed.user().getId()).isEqualTo(saved);
        assertThat(resumed.user().getProcessingStatus()).isEqualTo(ConsultationMessage.ProcessingStatus.SUCCEEDED);
        assertThat(resumed.reply().getContent()).isEqualTo(LocalFollowUp.RENT);
        assertThat(turns.send(id, token, input, null, key).reply().getId()).isEqualTo(resumed.reply().getId());
        assertThat(jdbc.queryForObject("select count(*) from message where session_id=?", Integer.class, id)).isEqualTo(2);
    }

    @Test
    void replaysAnswerEvenAfterItsQuestionIsNoLongerCurrent() {
        var session = sessions.create(true, "test");
        var id = session.sessionId();
        regions.update(id, session.sessionToken(), session.profileVersion(), RegionProfile.Region.ANSAN);
        onboardingAge.review(id, session.sessionToken(), new ChatAgeProfile.Review(session.profileVersion() + 1, null, null, null));
        var token = session.sessionToken();
        var question = turns.send(id, token, "자취해요").reply().getId();
        var key = UUID.randomUUID();
        var original = turns.send(id, token, "월세", question, key);
        var replay = turns.send(id, token, "월세", question, key);
        assertThat(replay.user().getId()).isEqualTo(original.user().getId());
        assertThat(replay.reply().getId()).isEqualTo(original.reply().getId());
        assertThatThrownBy(() -> turns.send(id, token, "전세", question, key))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> turns.send(id, token, "월세", null, key))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(jdbc.queryForObject("select count(*) from message where session_id=?", Integer.class, id)).isEqualTo(4);
        assertThatThrownBy(() -> turns.send(id, token, "새 메시지")).isInstanceOf(RateLimitExceeded.class);
        jdbc.update("update chat_send_window set started_at=dateadd('MINUTE',-1,current_timestamp) where session_id=?",id);
        turns.send(id, token, "새 메시지");
        sessions.delete(id, token);
        assertThat(jdbc.queryForObject("select count(*) from chat_send_window where session_id=?",Integer.class,id)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from chat_turn_request where session_id=?", Integer.class, id)).isZero();
    }
}
