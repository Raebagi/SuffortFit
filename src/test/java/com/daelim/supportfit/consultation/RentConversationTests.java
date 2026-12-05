package com.daelim.supportfit.consultation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties="supportfit.privacy-version=test-v1")
class RentConversationTests {
    @Autowired RentConversation conversation;
    @Autowired ConsultationSessionService sessions;
    @Autowired ChatMessages messages;
    @Autowired RentAnswerRepository answers;

    @Test void resumesRevisesRejectsStaleWritesAndErasesHistory() {
        var created = sessions.create(true, "test-v1");
        var id = created.sessionId();
        String token = created.sessionToken();
        var start = new RentConversation.Change(0, "START", null);
        assertThat(conversation.change(id, token, start).result().next()).isEqualTo("YEAR");
        assertThatThrownBy(() -> conversation.change(id, token, start)).isInstanceOf(ResponseStatusException.class);
        var excluded = conversation.change(id, token, new RentConversation.Change(1, "YEAR", "1980"));
        assertThat(excluded.result().status()).isEqualTo("조건 불일치");
        assertThat(conversation.read(id, token).result()).isEqualTo(excluded.result());
        conversation.change(id, token, new RentConversation.Change(2, "START", null));
        var corrected = conversation.change(id, token, new RentConversation.Change(3, "YEAR", "2000"));
        assertThat(corrected.result().next()).isEqualTo("SEPARATE");
        var session = sessions.requireOwnedSession(id, token);
        assertThat(messages.findBySessionOrderByCreatedAtAscIdAsc(session)).hasSize(8);
        sessions.delete(id, token);
        assertThat(answers.load(id).revision()).isZero();
        assertThat(messages.findBySessionOrderByCreatedAtAscIdAsc(session)).isEmpty();
    }
}
