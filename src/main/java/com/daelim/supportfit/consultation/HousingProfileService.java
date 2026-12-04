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
class HousingProfileService {
    private final ConsultationSessionService sessions;
    private final EntityManager entities;
    private final JdbcTemplate jdbc;

    HousingProfileService(ConsultationSessionService sessions, EntityManager entities, JdbcTemplate jdbc) {
        this.sessions = sessions;
        this.entities = entities;
        this.jdbc = jdbc;
    }

    @Transactional
    public void revise(UUID id, String token, int expectedVersion, HousingAnswer answer) {
        var session = sessions.requireOwnedSession(id, token);
        entities.refresh(session, LockModeType.PESSIMISTIC_WRITE);
        if (session.getProfileVersion() != expectedVersion) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "VERSION_CONFLICT");
        }
        String state = answer.state();
        int changed = jdbc.update("""
                update profile_fact set value_json=? format json, state=?, source_message_id=null,
                    confirmed_at=case when ?='CONFIRMED' then current_timestamp else null end,
                    updated_at=current_timestamp where session_id=? and field_key='housingType'
                """, answer.jsonValue(), state, state, id);
        if (changed == 0) {
            jdbc.update("""
                    insert into profile_fact(id,session_id,field_key,value_json,state,confirmed_at)
                    values(?,?,'housingType',? format json,?,case when ?='CONFIRMED' then current_timestamp else null end)
                    """, UUID.randomUUID(),id,answer.jsonValue(),state,state);
        }
        session.advanceProfileVersion();
    }
}
