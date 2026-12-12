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
    @Autowired ApplicationTracking applications;

    @Test void stepOnlyProgressIsVersionedAndOwnedByTheSession() {
        UUID version = RentAnswerRepository.NOTICE_VERSION;
        UUID step = UUID.randomUUID();
        var evidence = jdbc.queryForObject("select id from evidence_chunk where program_version_id=? and ordinal=1", UUID.class, version);
        jdbc.update("insert into program_step(id,program_version_id,ordinal,title,description,evidence_chunk_id) values(?,?,1,?,?,?)",
                step, version, "창구 방문", "원문에 안내된 수행기관에 방문하세요.", evidence);
        var owner = sessions.create(true, "test-v1");
        var other = sessions.create(true, "test-v1");
        var id = owner.sessionId();
        var token = owner.sessionToken();
        var kind = DocumentPreparation.Kind.STEP;
        preparation.update(id, token, version, step, true, 0, kind);
        assertThat(applications.read(id, token, version)).isEqualTo(new ApplicationRecord.View(ApplicationRecord.Status.PREPARING, 1, false));
        preparation.update(id, token, version, step, true, 1, kind);
        assertThat(applications.read(id, token, version).revision()).isEqualTo(1);
        assertThatThrownBy(() -> applications.update(id, token, version, 0, ApplicationRecord.Status.SUBMITTED_BY_USER))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(preparation.steps(id, token, version)).containsExactly(new DocumentPreparation.Item(step,"창구 방문",true,1,"원문에 안내된 수행기관에 방문하세요."));
        assertThat(preparation.overview(id, token)).singleElement().satisfies(row -> {
            assertThat(row.totalSteps()).isEqualTo(1);
            assertThat(row.completedSteps()).isEqualTo(1);
            assertThat(row.submittedByUser()).isFalse();
        });
        assertThat(preparation.overview(other.sessionId(), other.sessionToken())).isEmpty();
        assertThatThrownBy(() -> preparation.update(id, token, version, step, false, 0, kind)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> preparation.update(id, token, UUID.randomUUID(), step, false, 1, kind)).isInstanceOf(ResponseStatusException.class);
        preparation.update(id, token, version, step, false, 1, kind);
        assertThat(applications.read(id, token, version).revision()).isEqualTo(2);
        assertThat(preparation.overview(id, token)).isEmpty();
        sessions.delete(id, token);
        assertThat(jdbc.queryForObject("select count(*) from step_preparation where session_id=?", Integer.class, id)).isZero();
    }

    @Test void startsPreparationWithoutCheckingAnyItems() {
        var owner = sessions.create(true, "test-v1");
        var id = owner.sessionId();
        var token = owner.sessionToken();
        var version = RentAnswerRepository.NOTICE_VERSION;
        var preparing = ApplicationRecord.Status.PREPARING;
        assertThat(preparation.overview(id, token)).isEmpty();
        var started = applications.update(id, token, version, 0, preparing);
        assertThat(started.explicitlyStarted()).isTrue();
        assertThat(applications.update(id, token, version, started.revision(), preparing)).isEqualTo(started);
        assertThat(preparation.overview(id, token)).singleElement().satisfies(row -> {
            assertThat(row.prepared()).isZero();
            assertThat(row.status()).isEqualTo(preparing);
        });
        var cancelled = applications.update(id, token, version, started.revision(), ApplicationRecord.Status.CANCELLED);
        applications.update(id, token, version, cancelled.revision(), preparing);
        assertThat(preparation.overview(id, token)).singleElement().extracting(DocumentPreparation.Summary::status).isEqualTo(preparing);
    }

    @Test void selfReportedSubmissionSurvivesWithoutDocumentsAndCanBeWithdrawn() {
        var version = RentAnswerRepository.NOTICE_VERSION;
        var owner = sessions.create(true, "test-v1");
        var other = sessions.create(true, "test-v1");
        var id = owner.sessionId();
        var token = owner.sessionToken();
        var submitted = ApplicationRecord.Status.SUBMITTED_BY_USER;
        var preparing = ApplicationRecord.Status.PREPARING;
        assertThat(applications.read(id, token, version)).isEqualTo(new ApplicationRecord.View(preparing, 0, false));
        var saved = applications.update(id, token, version, 0, submitted);
        assertThat(applications.update(id, token, version, 1, submitted)).isEqualTo(saved);
        assertThat(preparation.overview(id, token)).singleElement().satisfies(row -> {
            assertThat(row.submittedByUser()).isTrue();
            assertThat(row.total()).isZero();
        });
        assertThat(applications.read(other.sessionId(), other.sessionToken(), version).status()).isEqualTo(preparing);
        assertThatThrownBy(() -> applications.read(id, other.sessionToken(), version))
                .isInstanceOf(ConsultationSessionService.SessionNotFoundException.class);
        assertThatThrownBy(() -> applications.update(id, token, version, 0, preparing)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> applications.update(id, token, UUID.randomUUID(), 0, submitted)).isInstanceOf(ResponseStatusException.class);
        assertThat(applications.update(id, token, version, 1, preparing).revision()).isEqualTo(2);
        assertThat(preparation.overview(id, token)).isEmpty();
        var cancelled = ApplicationRecord.Status.CANCELLED;
        assertThat(applications.update(id, token, version, 2, cancelled).revision()).isEqualTo(3);
        assertThat(preparation.overview(id, token)).singleElement().satisfies(row -> {
            assertThat(row.status()).isEqualTo(cancelled);
            assertThat(row.submittedByUser()).isFalse();
        });
        assertThatThrownBy(() -> applications.update(id, token, version, 3, submitted)).isInstanceOf(ResponseStatusException.class);
        assertThat(applications.update(id, token, version, 3, preparing).revision()).isEqualTo(4);
        sessions.delete(id, token);
        assertThat(jdbc.queryForObject("select count(*) from application where session_id=?", Integer.class, id)).isZero();
    }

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
        jdbc.update("insert into program_document(id,program_version_id,name,evidence_chunk_id) values(?,?,?,?)",
                UUID.randomUUID(),version,"미준비 서류",evidence);
        assertThat(preparation.overview(id,token)).isEmpty();
        var saved = preparation.update(id,token,version,document,true,0);
        var overview = preparation.overview(id,token);
        assertThat(overview).hasSize(1);
        assertThat(overview.get(0).prepared()).isEqualTo(1);
        assertThat(overview.get(0).total()).isEqualTo(2);
        assertThat(overview.get(0).versionId()).isEqualTo(version);
        assertThat(preparation.overview(other.sessionId(),other.sessionToken())).isEmpty();
        assertThat(preparation.read(id,token,version)).isEqualTo(saved);
        assertThat(saved).filteredOn(DocumentPreparation.Item::prepared).extracting(DocumentPreparation.Item::id).contains(document);
        assertThat(preparation.read(other.sessionId(),other.sessionToken(),version)).noneMatch(DocumentPreparation.Item::prepared);
        assertThatThrownBy(() -> preparation.update(id,other.sessionToken(),version,document,false,1))
                .isInstanceOf(ConsultationSessionService.SessionNotFoundException.class);
        assertThatThrownBy(() -> preparation.update(id,token,version,document,false,0)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> preparation.update(id,token,UUID.randomUUID(),document,false,1)).isInstanceOf(ResponseStatusException.class);
        assertThat(preparation.update(id,token,version,document,false,1)).noneMatch(DocumentPreparation.Item::prepared);
        assertThat(preparation.overview(id,token)).isEmpty();
        sessions.delete(id,token);
        assertThat(jdbc.queryForObject("select count(*) from document_preparation where session_id=?",Integer.class,id)).isZero();
    }
}
