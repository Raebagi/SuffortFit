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
    @Autowired ChatTurnService turns;
    @Autowired ConsultationSessionService sessions;
    @Autowired JdbcTemplate jdbc;

    @Test
    void replaysAnswerEvenAfterItsQuestionIsNoLongerCurrent() {
        var session = sessions.create(true, "test");
        var id = session.sessionId();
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
