package com.daelim.supportfit.consultation;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class ConsultationSessionTests {
    @Test
    void storedSessionStartsAtVersionOneAndExpiresExactlyOneDayLater(@Autowired EntityManager entities) {
        var created = Instant.parse("2026-12-01T00:00:00Z");
        var session = new ConsultationSession("test-token-digest", "test-policy-v1", created);
        entities.persist(session);
        entities.flush();
        entities.clear();

        var stored = entities.find(ConsultationSession.class, session.getId());
        var expiry = Instant.parse("2026-12-02T00:00:00Z");
        assertThat(stored.getProfileVersion()).isOne();
        assertThat(stored.isExpiredAt(expiry.minusNanos(1))).isFalse();
        assertThat(stored.isExpiredAt(expiry)).isTrue();
    }
}
