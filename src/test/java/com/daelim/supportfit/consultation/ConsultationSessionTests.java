package com.daelim.supportfit.consultation;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class ConsultationSessionTests {
    @Test
    void storedSessionStartsAtVersionOneAndExpiresExactlyOneDayLater(
            @Autowired ConsultationSessionRepository sessions, @Autowired EntityManager entities) {
        var created = Instant.parse("2026-12-01T00:00:00Z");
        var session = new ConsultationSession("test-token-digest", "test-policy-v1", created);
        sessions.saveAndFlush(session);
        entities.clear();

        var stored = sessions.findById(session.getId()).orElseThrow();
        var expiry = Instant.parse("2026-12-02T00:00:00Z");
        assertThat(stored.getProfileVersion()).isOne();
        assertThat(stored.isExpiredAt(expiry.minusNanos(1))).isFalse();
        assertThat(stored.isExpiredAt(expiry)).isTrue();
    }

    @Test
    void unknownSessionIdReturnsEmpty(@Autowired ConsultationSessionRepository sessions) {
        assertThat(sessions.findById(UUID.randomUUID())).isEmpty();
    }
}
