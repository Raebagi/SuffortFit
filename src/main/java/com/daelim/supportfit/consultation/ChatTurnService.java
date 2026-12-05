package com.daelim.supportfit.consultation;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ChatTurnService {
    private final ConsultationSessionService sessions;
    private final ChatMessages messages;
    private final LocalFollowUp assistant;
    private final EntityManager entities;
    private final ChatAgeProfile ageProfile;
    private final JdbcTemplate jdbc;

    ChatTurnService(ConsultationSessionService sessions, ChatMessages messages, LocalFollowUp assistant,
            EntityManager entities, ChatAgeProfile ageProfile, JdbcTemplate jdbc) {
        this.sessions = sessions;
        this.messages = messages;
        this.assistant = assistant;
        this.entities = entities;
        this.ageProfile = ageProfile;
        this.jdbc = jdbc;
    }

    @Transactional
    public Turn send(UUID id, String token, String content) {
        return send(id, token, content, null);
    }

    @Transactional
    public Turn send(UUID id, String token, String content, UUID respondingTo) {
        var session = sessions.requireOwnedSession(id, token);
        entities.refresh(session, LockModeType.PESSIMISTIC_WRITE);
        var history = messages.findBySessionOrderByCreatedAtAscIdAsc(session);
        HousingAnswer housing = null;
        if (respondingTo != null) {
            var last = history.isEmpty() ? null : history.get(history.size() - 1);
            if (last == null || !last.getId().equals(respondingTo) || HousingAnswer.choices(last).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "질문 상태가 변경되었습니다.");
            }
            housing = HousingAnswer.parse(content);
        }
        var time = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (!history.isEmpty()) {
            var previous = history.get(history.size() - 1).getCreatedAt();
            if (!time.isAfter(previous)) time = previous.plus(1, ChronoUnit.MICROS);
        }
        var user = ConsultationMessage.userInput(session, content, time);
        var reply = ConsultationMessage.reply(session, assistant.next(history, content), time.plus(1, ChronoUnit.MICROS));
        user.markProcessed();
        var savedUser = messages.saveAndFlush(user);
        ageProfile.propose(session, savedUser);
        if (housing != null) {
            String state = housing.state();
            jdbc.update("""
                    insert into profile_fact(id,session_id,field_key,value_json,state,source_message_id,confirmed_at)
                    values(?,?,'housingType',? format json,?,?,case when ?='CONFIRMED' then current_timestamp else null end)
                    """, UUID.randomUUID(), id, "CONFIRMED".equals(state) ? "\"" + housing.name() + "\"" : null,
                    state, savedUser.getId(), state);
            session.advanceProfileVersion();
        }
        return new Turn(savedUser, messages.save(reply));
    }

    record Turn(ConsultationMessage user, ConsultationMessage reply) {}
}
