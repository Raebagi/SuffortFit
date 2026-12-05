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
