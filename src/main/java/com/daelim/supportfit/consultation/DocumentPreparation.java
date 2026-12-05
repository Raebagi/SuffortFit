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
    record Item(UUID id, String name, boolean prepared, int revision) {}
    private final ConsultationSessionService sessions;
    private final EntityManager entities;
    private final JdbcTemplate jdbc;
    DocumentPreparation(ConsultationSessionService sessions, EntityManager entities, JdbcTemplate jdbc) {
        this.sessions = sessions;
        this.entities = entities;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly=true)
    public List<Item> read(UUID session, String token, UUID version) {
        sessions.requireOwnedSession(session, token);
        return items(session, version);
    }

    record Summary(UUID versionId, String title, String officialUrl, long prepared, long total, boolean current,
                   boolean submittedByUser) {}

    @Transactional(readOnly=true)
    public List<Summary> overview(UUID session, String token) {
        sessions.requireOwnedSession(session, token);
        return jdbc.query("""
                select v.id,v.title,v.official_url,count(case when c.prepared then 1 end),count(d.id),
                       case when p.current_version_id=v.id then true else false end,
                       case when a.status='SUBMITTED_BY_USER' then true else false end
                from program_version v left join program_document d on v.id=d.program_version_id
                join program p on p.id=v.program_id join data_source s on s.id=p.source_id
                left join document_preparation c on c.document_id=d.id and c.session_id=?
                left join application a on a.program_version_id=v.id and a.session_id=?
                where v.verification_status='REVIEWED' and s.enabled
                group by v.id,v.title,v.official_url,p.current_version_id,a.status
                having count(case when c.prepared then 1 end)>0 or a.status='SUBMITTED_BY_USER'
                order by v.title,v.id
                """, (r,n) -> new Summary(r.getObject(1,UUID.class),r.getString(2),r.getString(3),
                r.getLong(4),r.getLong(5),r.getBoolean(6),r.getBoolean(7)),session,session);
    }

    private List<Item> items(UUID session, UUID version) {
        return jdbc.query("""
                select d.id,d.name,coalesce(c.prepared,false),coalesce(c.revision,0)
                from program_document d join program_version v on d.program_version_id=v.id
                join program p on p.id=v.program_id join data_source s on s.id=p.source_id
                join evidence_chunk e on e.id=d.evidence_chunk_id
                left join document_preparation c on c.session_id=? and c.document_id=d.id
                where v.id=? and v.verification_status='REVIEWED' and s.enabled
                order by e.ordinal,d.name,d.id
                """, (r,n) -> new Item(r.getObject(1,UUID.class), r.getString(2),r.getBoolean(3),r.getInt(4)),session,version);
    }

    @Transactional
    public List<Item> update(UUID session, String token, UUID version, UUID document, boolean prepared, int revision) {
        var owner = sessions.requireOwnedSession(session, token);
        entities.refresh(owner, LockModeType.PESSIMISTIC_WRITE);
        var current = items(session,version);
        var item = current.stream().filter(i -> i.id().equals(document)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (item.revision() != revision) throw new ResponseStatusException(HttpStatus.CONFLICT);
        if (item.prepared() == prepared) return current;
        jdbc.update("""
                merge into document_preparation(session_id,document_id,prepared,revision)
                key(session_id,document_id) values(?,?,?,?)
                """, session,document,prepared,revision+1);
        return items(session,version);
    }
}
