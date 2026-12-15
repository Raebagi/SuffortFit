package com.daelim.supportfit.consultation;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "supportfit.privacy-version=test")
class ExpiredSessionCleanupTests {
    @Autowired ConsultationSessionService sessions;
    @Autowired ChatTurnService turns;
    @Autowired SampleChecklist checklist;
    @Autowired ExpiredSessionCleanup cleanup;
    @Autowired JdbcTemplate jdbc;

    @Test
    void purgesExpiredConversationAndKeepsActiveConversationOnRepeatedRuns() {
        var expired = sessions.create(true, "test");
        var active = sessions.create(true, "test");
        for (var session : java.util.List.of(expired, active)) {
            turns.send(session.sessionId(), session.sessionToken(), "25살입니다", null, UUID.randomUUID());
            checklist.set(session.sessionId(), session.sessionToken(), SampleChecklist.Item.AGE, true, 1);
        }
        var now = Instant.now();
        jdbc.update("update consultation_session set created_at=?, expires_at=? where id=?",
                now.minus(25, ChronoUnit.HOURS), now.minus(1, ChronoUnit.HOURS), expired.sessionId());

        cleanup.deleteExpiredSessions();
        cleanup.deleteExpiredSessions();

        for (String table : java.util.List.of("message", "profile_fact", "chat_turn_request", "sample_checklist",
                "sample_checklist_done")) {
            String sql = "select count(*) from " + table + " where session_id=?";
            assertThat(jdbc.queryForObject(sql, Integer.class, expired.sessionId())).as(table).isZero();
            assertThat(jdbc.queryForObject(sql, Integer.class, active.sessionId())).as(table).isPositive();
        }
        assertThat(jdbc.queryForObject("select count(*) from consultation_session where id=?", Integer.class,
                expired.sessionId())).isZero();
        sessions.delete(active.sessionId(), active.sessionToken());
    }
}
