package com.daelim.supportfit.consultation;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class RegionProfile {
    enum Region { ANSAN, OTHER, SKIP }
    record View(String state, Region region) {}
    private static final Pattern ANSAN = Pattern.compile("안산(?:시)?(?:에서?|에)?\\s*(?:살|사는|삽니다|거주|자취)");
    private final JdbcTemplate jdbc;
    private final ConsultationSessionService sessions;
    private final EntityManager entities;
    RegionProfile(JdbcTemplate jdbc, ConsultationSessionService sessions, EntityManager entities) {
        this.jdbc = jdbc;
        this.sessions = sessions;
        this.entities = entities;
    }

    void propose(ConsultationSession session, ConsultationMessage message) {
        if (!ANSAN.matcher(message.getContent()).find() || read(session.getId()) != null) return;
        jdbc.update("""
                insert into profile_fact(id,session_id,field_key,value_json,state,source_message_id)
                values(?,?,'region','"ANSAN"' format json,'PROPOSED',?)
                """, UUID.randomUUID(), session.getId(), message.getId());
        session.advanceProfileVersion();
    }

    View read(UUID id) {
        return jdbc.query("""
                select state, trim(both '"' from cast(value_json as varchar)) from profile_fact
                where session_id=? and field_key='region'
                """, rs -> rs.next() ? new View(rs.getString(1), rs.getString(2) == null
                ? Region.SKIP : Region.valueOf(rs.getString(2))) : null, id);
    }

    @Transactional
    public void update(UUID id, String token, int version, Region region) {
        var session = sessions.requireOwnedSession(id, token);
        entities.refresh(session, LockModeType.PESSIMISTIC_WRITE);
        if (version != session.getProfileVersion()) throw new ResponseStatusException(HttpStatus.CONFLICT);
        boolean skip = region == Region.SKIP;
        String state = skip ? "SKIPPED" : "CONFIRMED";
        if (new View(state, region).equals(read(id))) return;
        jdbc.update("delete from profile_fact where session_id=? and field_key='region'", id);
        jdbc.update("""
                insert into profile_fact(id,session_id,field_key,value_json,state,confirmed_at)
                values(?,?,'region',? format json,?,case when ?='CONFIRMED' then current_timestamp else null end)
                """, UUID.randomUUID(), id, skip ? null : "\"" + region.name() + "\"", state, state);
        session.advanceProfileVersion();
    }
}
