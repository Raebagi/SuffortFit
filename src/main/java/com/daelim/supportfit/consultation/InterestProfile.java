package com.daelim.supportfit.consultation;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
class InterestProfile {
    enum Field { HOUSING, EMPLOYMENT, EDUCATION, LIVING, STARTUP }

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final ConsultationSessionService sessions;
    private final EntityManager entities;

    InterestProfile(JdbcTemplate jdbc, ObjectMapper json, ConsultationSessionService sessions, EntityManager entities) {
        this.jdbc = jdbc;
        this.json = json;
        this.sessions = sessions;
        this.entities = entities;
    }

    List<Field> read(UUID id) {
        return jdbc.query("select value_json from profile_fact where session_id=? and field_key='interests'",
                rs -> rs.next() ? List.of(json.readValue(rs.getBytes(1), Field[].class)) : List.of(), id);
    }

    @Transactional
    public void update(UUID id, String token, int version, List<Field> fields) {
        var session = sessions.requireOwnedSession(id, token);
        entities.refresh(session, LockModeType.PESSIMISTIC_WRITE);
        if (session.getProfileVersion() != version) throw new ResponseStatusException(HttpStatus.CONFLICT);
        if (fields.stream().distinct().count() != fields.size()) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT);
        var selection = fields.stream().sorted().toList();
        if (read(id).equals(selection)) return;
        jdbc.update("delete from profile_fact where session_id=? and field_key='interests'", id);
        if (!selection.isEmpty()) {
            jdbc.update("""
                insert into profile_fact(id,session_id,field_key,value_json,state,confirmed_at)
                values(?,?,'interests',? format json,'CONFIRMED',current_timestamp)
                """, UUID.randomUUID(), id, json.writeValueAsString(selection));
        }
        session.advanceProfileVersion();
    }
}
