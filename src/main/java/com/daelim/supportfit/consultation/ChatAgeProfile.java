package com.daelim.supportfit.consultation;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class ChatAgeProfile {
    private static final Pattern AGE = Pattern.compile("(?<![0-9])([0-9]{1,3})\\s*(?:살|세)");
    private final JdbcTemplate jdbc;
    private final ConsultationSessionService sessions;
    private final EntityManager entities;

    ChatAgeProfile(JdbcTemplate jdbc, ConsultationSessionService sessions, EntityManager entities) {
        this.jdbc = jdbc;
        this.sessions = sessions;
        this.entities = entities;
    }

    void propose(ConsultationSession session, ConsultationMessage input) {
        var matches = AGE.matcher(input.getContent());
        if (!matches.find()) return;
        int years = Integer.parseInt(matches.group(1));
        if (years > 120 || matches.find()) return;
        int inserted = jdbc.update("""
                insert into profile_fact(id,session_id,field_key,value_json,state,source_message_id)
                select ?,?,'ageYears',? format json,'PROPOSED',?
                where not exists(select 1 from profile_fact where session_id=? and field_key='ageYears')
                """, UUID.randomUUID(), session.getId(), Integer.toString(years), input.getId(), session.getId());
        if (inserted == 1) session.advanceProfileVersion();
    }

    @Transactional(readOnly = true)
    public View get(UUID id, String token) {
        var session = sessions.requireOwnedSession(id, token);
        return view(session);
    }

    private View view(ConsultationSession session) {
        return jdbc.query("""
                select cast(value_json as varchar), state from profile_fact
                where session_id=? and field_key='ageYears'
                """, rs -> {
                    if (!rs.next()) return new View(session.getProfileVersion(), null, null);
                    String value = rs.getString(1);
                    return new View(session.getProfileVersion(), value == null ? null : Integer.valueOf(value), rs.getString(2));
                }, session.getId());
    }

    @Transactional
    public View review(UUID id, String token, Review change) {
        var session = sessions.requireOwnedSession(id, token);
        entities.refresh(session, LockModeType.PESSIMISTIC_WRITE);
        if (session.getProfileVersion() != change.expectedProfileVersion()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "VERSION_CONFLICT");
        }
        String state = change.years() == null ? "SKIPPED" : "CONFIRMED";
        int changed = jdbc.update("""
                update profile_fact set value_json=? format json,state=?,
                    confirmed_at=case when ?='CONFIRMED' then current_timestamp else null end,updated_at=current_timestamp
                where session_id=? and field_key='ageYears'
                """, change.years() == null ? null : change.years().toString(), state, state, id);
        if (changed == 0) throw new ResponseStatusException(HttpStatus.CONFLICT);
        session.advanceProfileVersion();
        return view(session);
    }

    record Review(int expectedProfileVersion, @Min(0) @Max(120) Integer years) {}
    record View(int profileVersion, Integer years, String state) {}
}
