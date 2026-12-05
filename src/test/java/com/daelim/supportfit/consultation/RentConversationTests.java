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

    @Autowired RegionProfile regions;
    @Autowired ChatAgeProfile profiles;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void preservesOriginalDecisionAfterNoticeOrProfileChanges() {
        var created = sessions.create(true, "test-v1");
        var id = created.sessionId();
        String token = created.sessionToken();
        conversation.change(id, token, new RentConversation.Change(0, "START", null));
        conversation.change(id, token, new RentConversation.Change(1, "YEAR", "1980"));
        var original = conversation.snapshots(id, token).get(0);
        jdbc.update("update program set current_version_id=null where current_version_id=?", original.noticeVersion());
        assertThat(conversation.snapshots(id, token).get(0).stale()).isTrue();
        jdbc.update("update program set current_version_id=? where external_id='WWW13/1667910'", original.noticeVersion());
        assertThat(conversation.snapshots(id, token).get(0).stale()).isFalse();
        regions.update(id, token, profiles.get(id, token).profileVersion(), RegionProfile.Region.ANSAN);
        var past = conversation.snapshots(id, token).get(0);
        assertThat(past.stale()).isTrue();
        assertThat(past.status()).isEqualTo(original.status());
        assertThat(past.reasons()).isEqualTo(original.reasons());
    }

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
        var original = conversation.snapshots(id, token).get(0);
        assertThat(original.stale()).isFalse();
        assertThat(original.status()).isEqualTo(excluded.result().status());
        assertThatThrownBy(() -> conversation.snapshots(id, "invalid")).isInstanceOf(RuntimeException.class);
        conversation.change(id, token, new RentConversation.Change(2, "START", null));
        var corrected = conversation.change(id, token, new RentConversation.Change(3, "YEAR", "2000"));
        assertThat(corrected.result().next()).isEqualTo("SEPARATE");
        var old = conversation.snapshots(id, token).get(0);
        assertThat(old.stale()).isTrue();
        assertThat(old.reasons()).isEqualTo(original.reasons());
        var session = sessions.requireOwnedSession(id, token);
        assertThat(messages.findBySessionOrderByCreatedAtAscIdAsc(session)).hasSize(8);
        sessions.delete(id, token);
        assertThat(answers.load(id).revision()).isZero();
        assertThat(messages.findBySessionOrderByCreatedAtAscIdAsc(session)).isEmpty();
    }
}
