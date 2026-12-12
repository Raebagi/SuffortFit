package com.daelim.supportfit.consultation;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class ApplicationTracking {
    private final ApplicationRecords records;
    private final ConsultationSessionService sessions;
    private final EntityManager entities;
    private final JdbcTemplate jdbc;

    ApplicationTracking(ApplicationRecords records, ConsultationSessionService sessions, EntityManager entities, JdbcTemplate jdbc) {
        this.records = records;
        this.sessions = sessions;
        this.entities = entities;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public ApplicationRecord.View read(UUID session, String token, UUID version) {
        sessions.requireOwnedSession(session, token);
        return record(session, version).view();
    }

    @Transactional
    public ApplicationRecord.View update(UUID session, String token, UUID version, int revision, ApplicationRecord.Status status) {
        var owner = sessions.requireOwnedSession(session, token);
        entities.refresh(owner, LockModeType.PESSIMISTIC_WRITE);
        var record = record(session, version);
        var previous = record.view();
        if (previous.revision() != revision) throw new ResponseStatusException(HttpStatus.CONFLICT);
        if (status == ApplicationRecord.Status.PREPARING && previous.status() != ApplicationRecord.Status.SUBMITTED_BY_USER) {
            if (previous.status() == status && previous.explicitlyStarted()) return previous;
            record.startPreparation();
            return records.saveAndFlush(record).view();
        }
        if (previous.status() == status) return previous;
        if (previous.status() != ApplicationRecord.Status.PREPARING && status != ApplicationRecord.Status.PREPARING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "준비 상태로 돌아간 뒤 변경해주세요.");
        }
        record.change(status);
        return records.saveAndFlush(record).view();
    }

    private ApplicationRecord record(UUID session, UUID version) {
        boolean accessible = Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from program_version v join program p on p.id=v.program_id
                    join data_source s on s.id=p.source_id where v.id=? and s.enabled and v.verification_status='REVIEWED')
                """, Boolean.class, version));
        if (!accessible) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return records.findBySessionIdAndProgramVersionId(session, version)
                .orElseGet(() -> new ApplicationRecord(session, version));
    }
}
