package com.daelim.supportfit.consultation;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Transactional
class ConsultationMessageTests {
    @Autowired EntityManager entities;
    @Autowired ConsultationSessionRepository sessions;

    @Test
    void storesPendingUserInputAndDeletesItWithSession() {
        var now = Instant.now();
        var session = sessions.save(new ConsultationSession("test-message-digest", "test", now));
        String content = "가".repeat(2000);
        var message = ConsultationMessage.userInput(session, content, now);
        entities.persist(message);
        entities.flush();
        entities.clear();

        var stored = entities.find(ConsultationMessage.class, message.getId());
        assertThat(stored.getContent()).isEqualTo(content);
        assertThat(stored.getRole()).isEqualTo(ConsultationMessage.Role.USER);
        assertThat(stored.getProcessingStatus()).isEqualTo(ConsultationMessage.ProcessingStatus.PENDING);

        sessions.removeSession(session.getId());
        entities.clear();
        assertThat(entities.find(ConsultationMessage.class, message.getId())).isNull();
    }

    @Test
    void rejectsEmptyAndOversizedInput() {
        var now = Instant.now();
        var session = new ConsultationSession("test-message-digest", "test", now);
        for (String invalid : new String[]{null, "", "  ", "가".repeat(2001)}) {
            assertThatIllegalArgumentException().isThrownBy(() -> ConsultationMessage.userInput(session, invalid, now));
        }
    }
}
