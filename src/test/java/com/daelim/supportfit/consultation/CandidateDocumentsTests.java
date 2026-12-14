package com.daelim.supportfit.consultation;

import com.daelim.supportfit.program.AnsanNoticeIndex.Board;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties="supportfit.privacy-version=test-v1")
@Transactional
class CandidateDocumentsTests {
    @Autowired CandidateDocuments documents;
    @Autowired ConsultationSessionService sessions;
    @Autowired JdbcTemplate jdbc;
    @Autowired ChatTurnService chat;

    @Test void savesOnlyCurrentOwnerAndCurrentDocumentPositions() {
        var revision = Instant.parse("2026-12-01T01:00:00Z");
        jdbc.update("insert into ansan_notice_index values('B0214','18',current_date,'보증료 지원','보증료지원',current_timestamp)");
        jdbc.update("""
                insert into ansan_body values('B0214','18','보증료 지원',?,true,'','[]','["신청서","등본"]')
                """, java.sql.Timestamp.from(revision));
        var owner = sessions.create(true, "test-v1");
        var other = sessions.create(true, "test-v1");
        var id = owner.sessionId();
        var token = owner.sessionToken();
        assertThat(chat.send(id, token, "보증료 지원 뭘 준비해요?").reply().getContent()).contains("신청서", "등본");
        assertThat(documents.current(id, token, Board.B0214, "18").done()).isEmpty();
        for (int n = 0; n < 2; n++) documents.mark(id, token, Board.B0214, "18", revision, 1, true);
        assertThat(documents.current(id, token, Board.B0214, "18").done()).containsExactly(1);
        assertThat(documents.list(id, token)).singleElement().satisfies(row -> assertThat(row.done()).containsExactly(1));
        assertThat(documents.list(other.sessionId(), other.sessionToken())).isEmpty();
        documents.mark(id, token, Board.B0214, "18", revision, 1, false);
        assertThat(documents.list(id, token)).isEmpty();
        documents.mark(id, token, Board.B0214, "18", revision, 0, true);
        jdbc.update("update ansan_body set checked_at=current_timestamp where source_number='18'");
        assertThat(documents.list(id, token)).isEmpty();
        assertThatThrownBy(() -> documents.mark(id, token, Board.B0214, "18", revision, 0, true))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> documents.list(id, other.sessionToken()))
                .isInstanceOf(ConsultationSessionService.SessionNotFoundException.class);
    }
}
