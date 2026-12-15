package com.daelim.supportfit.consultation;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class DocumentPreparation {
    record Item(UUID id, String name, boolean prepared, int revision, String description) {}
    private final ConsultationSessionService sessions;
    private final EntityManager entities;
    private final JdbcTemplate jdbc;
    private final ApplicationRecords applications;
    DocumentPreparation(ConsultationSessionService sessions, EntityManager entities, JdbcTemplate jdbc, ApplicationRecords applications) {
        this.applications = applications;
        this.sessions = sessions;
        this.entities = entities;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly=true)
    public List<Item> read(UUID session, String token, UUID version) {
        sessions.requireOwnedSession(session, token);
        return items(session, version, Kind.DOCUMENT);
    }

    enum Kind { DOCUMENT, STEP }

    @Transactional(readOnly=true)
    public List<Item> steps(UUID session, String token, UUID version) {
        sessions.requireOwnedSession(session, token);
        return items(session, version, Kind.STEP);
    }

    record Summary(UUID versionId, String title, String officialUrl, long prepared, long total, boolean current,
                   boolean submittedByUser, long completedSteps, long totalSteps, ApplicationRecord.Status status) {
        public String getChecklistProgram() {
            if (!current) return null;
            if (SampleChecklist.INTERVIEW_VERSION.equals(versionId)) return "ansan-interview-2026-v1";
            if (RentAnswerRepository.NOTICE_VERSION.equals(versionId)) return "ansan-rent-2026-v2";
            return null;
        }
    }

    @Transactional(readOnly=true)
    public List<Summary> overview(UUID session, String token) {
        sessions.requireOwnedSession(session, token);
        return jdbc.query("""
                select v.id,v.title,v.official_url,coalesce(d.done,0),coalesce(d.total,0),
                       case when p.current_version_id=v.id then true else false end,
                       case when a.status='SUBMITTED_BY_USER' then true else false end,
                       coalesce(t.done,0),coalesce(t.total,0),coalesce(a.status,'PREPARING')
                from program_version v
                join program p on p.id=v.program_id join data_source s on s.id=p.source_id
                left join (select d.program_version_id,count(*) total,count(case when c.prepared then 1 end) done
                    from program_document d left join document_preparation c on c.document_id=d.id and c.session_id=?
                    group by d.program_version_id) d on d.program_version_id=v.id
                left join (select t.program_version_id,count(*) total,count(case when c.prepared then 1 end) done
                    from program_step t left join step_preparation c on c.step_id=t.id and c.session_id=?
                    group by t.program_version_id) t on t.program_version_id=v.id
                left join application a on a.program_version_id=v.id and a.session_id=?
                where v.verification_status='REVIEWED' and s.enabled
                and (a.explicitly_started=true or d.done>0 or t.done>0 or a.status in ('SUBMITTED_BY_USER','CANCELLED'))
                order by v.title,v.id
                """, (r,n) -> new Summary(r.getObject(1,UUID.class),r.getString(2),r.getString(3),
                r.getLong(4),r.getLong(5),r.getBoolean(6),r.getBoolean(7),r.getLong(8),r.getLong(9),
                ApplicationRecord.Status.valueOf(r.getString(10))),session,session,session);
    }

    private List<Item> items(UUID session, UUID version, Kind kind) {
        String sql = kind == Kind.STEP ? """
                select t.id,t.title,coalesce(c.prepared,false),coalesce(c.revision,0),t.description
                from program_step t join program_version v on t.program_version_id=v.id
                join program p on p.id=v.program_id join data_source s on s.id=p.source_id
                left join step_preparation c on c.session_id=? and c.step_id=t.id
                where v.id=? and v.verification_status='REVIEWED' and s.enabled order by t.ordinal
                """ : """
                select d.id,d.name,coalesce(c.prepared,false),coalesce(c.revision,0),d.description
                from program_document d join program_version v on d.program_version_id=v.id
                join program p on p.id=v.program_id join data_source s on s.id=p.source_id
                join evidence_chunk e on e.id=d.evidence_chunk_id
                left join document_preparation c on c.session_id=? and c.document_id=d.id
                where v.id=? and v.verification_status='REVIEWED' and s.enabled
                order by e.ordinal,d.name,d.id
                """;
        return jdbc.query(sql, (r,n) -> new Item(r.getObject(1,UUID.class), r.getString(2),r.getBoolean(3),r.getInt(4),r.getString(5)),session,version);
    }

    @Transactional
    public List<Item> update(UUID session, String token, UUID version, UUID document, boolean prepared, int revision) {
        return update(session, token, version, document, prepared, revision, Kind.DOCUMENT);
    }

    @Transactional
    public List<Item> update(UUID session, String token, UUID version, UUID itemId, boolean prepared, int revision, Kind kind) {
        var owner = sessions.requireOwnedSession(session, token);
        entities.refresh(owner, LockModeType.PESSIMISTIC_WRITE);
        var current = items(session,version,kind);
        var item = current.stream().filter(i -> i.id().equals(itemId)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (item.revision() != revision) throw new ResponseStatusException(HttpStatus.CONFLICT);
        if (item.prepared() == prepared) return current;
        String sql = kind == Kind.STEP ? """
                merge into step_preparation(session_id,step_id,prepared,revision)
                key(session_id,step_id) values(?,?,?,?)
                """ : """
                merge into document_preparation(session_id,document_id,prepared,revision)
                key(session_id,document_id) values(?,?,?,?)
                """;
        jdbc.update(sql, session,itemId,prepared,revision+1);
        var application = applications.findBySessionIdAndProgramVersionId(session, version)
                .orElseGet(() -> new ApplicationRecord(session, version));
        application.preparationChanged();
        applications.saveAndFlush(application);
        return items(session,version,kind);
    }
}
