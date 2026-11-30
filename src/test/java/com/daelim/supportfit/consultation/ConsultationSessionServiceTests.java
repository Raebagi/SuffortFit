package com.daelim.supportfit.consultation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "supportfit.privacy-version=test-v1")
@Transactional
class ConsultationSessionServiceTests {
    @Autowired ConsultationSessionService service;
    @Autowired ConsultationSessionRepository sessions;
    @Autowired JdbcTemplate jdbc;

    @Test
    void issuesTokenAndStoresItsDigest() throws Exception {
        var result = service.create(true, "test-v1");
        sessions.flush();
        var storedHash = jdbc.queryForObject("select token_hash from consultation_session where id = ?",
                String.class, result.sessionId());
        var expected = MessageDigest.getInstance("SHA-256")
                .digest(result.sessionToken().getBytes(StandardCharsets.US_ASCII));
        assertThat(storedHash).isEqualTo(HexFormat.of().formatHex(expected));
        assertThat(result.profileVersion()).isOne();
        assertThat(result.toString()).doesNotContain(result.sessionToken());
    }

    @Test
    void requiresConsentToCurrentVersion() {
        long before = sessions.count();
        assertThatThrownBy(() -> service.create(false, "test-v1"))
                .isInstanceOf(ConsultationSessionService.ConsentRequiredException.class);
        assertThatThrownBy(() -> service.create(true, "old"))
                .isInstanceOf(ConsultationSessionService.ConsentRequiredException.class);
        assertThat(sessions.count()).isEqualTo(before);
    }
}
