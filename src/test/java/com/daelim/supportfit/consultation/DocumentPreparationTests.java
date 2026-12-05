package com.daelim.supportfit.consultation;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties="supportfit.privacy-version=test-v1")
@Transactional
class DocumentPreparationTests {
    @Autowired DocumentPreparation preparation;
    @Autowired ConsultationSessionService sessions;
    @Autowired JdbcTemplate jdbc;

    @Test void restoresOnlyOwnedProgressAndProtectsAgainstStaleChanges() {
        var version = RentAnswerRepository.NOTICE_VERSION;
        var document = UUID.randomUUID();
        var evidence = jdbc.queryForObject("select id from evidence_chunk where program_version_id=? and ordinal=1",UUID.class,version);
        jdbc.update("insert into program_document(id,program_version_id,name,evidence_chunk_id) values(?,?,?,?)",
                document,version,"테스트 서류",evidence);
        var session = sessions.create(true,"test-v1");
        var other = sessions.create(true,"test-v1");
        var id = session.sessionId();
        var token = session.sessionToken();
        var saved = preparation.update(id,token,version,document,true,0);
        assertThat(preparation.read(id,token,version)).isEqualTo(saved);
        assertThat(saved).filteredOn(DocumentPreparation.Item::prepared).extracting(DocumentPreparation.Item::id).contains(document);
        assertThat(preparation.read(other.sessionId(),other.sessionToken(),version)).noneMatch(DocumentPreparation.Item::prepared);
        assertThatThrownBy(() -> preparation.update(id,other.sessionToken(),version,document,false,1))
                .isInstanceOf(ConsultationSessionService.SessionNotFoundException.class);
        assertThatThrownBy(() -> preparation.update(id,token,version,document,false,0)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> preparation.update(id,token,UUID.randomUUID(),document,false,1)).isInstanceOf(ResponseStatusException.class);
        assertThat(preparation.update(id,token,version,document,false,1)).noneMatch(DocumentPreparation.Item::prepared);
        sessions.delete(id,token);
        assertThat(jdbc.queryForObject("select count(*) from document_preparation where session_id=?",Integer.class,id)).isZero();
    }
}
