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
    private final InterestProfile interests;
    private final ChatSendLimit sendLimit;

    ChatTurnService(ConsultationSessionService sessions, ChatMessages messages, LocalFollowUp assistant,
            EntityManager entities, ChatAgeProfile ageProfile, JdbcTemplate jdbc, InterestProfile interests, ChatSendLimit sendLimit) {
        this.sendLimit = sendLimit;
        this.interests = interests;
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
        return send(id, token, content, respondingTo, null);
    }

    @Transactional
    public Turn send(UUID id, String token, String content, UUID respondingTo, UUID key) {
        var session = sessions.requireOwnedSession(id, token);
        entities.refresh(session, LockModeType.PESSIMISTIC_WRITE);
        if (key != null) {
            var previous = replay(id, key, content, respondingTo);
            if (previous != null) return previous;
        }
        sendLimit.reserve(id, Instant.now());
        var history = messages.findBySessionOrderByCreatedAtAscIdAsc(session);
        boolean housingAnswered = Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists(select 1 from profile_fact where session_id=? and field_key='housingType')",Boolean.class,id));
        HousingAnswer housing = null;
        if (respondingTo != null) {
            var last = history.isEmpty() ? null : history.get(history.size() - 1);
            if (housingAnswered || last == null || !last.getId().equals(respondingTo) || HousingAnswer.choices(last).isEmpty()) {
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
        var reply = ConsultationMessage.reply(session, assistant.next(history, content, !interests.read(id).isEmpty(), housingAnswered), time.plus(1, ChronoUnit.MICROS));
        user.markProcessed();
        var savedUser = messages.saveAndFlush(user);
        ageProfile.propose(session, savedUser);
        if (housing != null) {
            String state = housing.state();
            jdbc.update("""
                    insert into profile_fact(id,session_id,field_key,value_json,state,source_message_id,confirmed_at)
                    values(?,?,'housingType',? format json,?,?,case when ?='CONFIRMED' then current_timestamp else null end)
                    """, UUID.randomUUID(), id, housing.jsonValue(),
                    state, savedUser.getId(), state);
            session.advanceProfileVersion();
        }
        var turn = new Turn(savedUser, messages.save(reply));
        if (key != null) {
            messages.flush();
            jdbc.update("insert into chat_turn_request(session_id,request_key,responding_to,user_id,reply_id) values(?,?,?,?,?)",
                    id, key, respondingTo, savedUser.getId(), turn.reply().getId());
        }
        return turn;
    }

    private Turn replay(UUID id, UUID key, String content, UUID respondingTo) {
        return jdbc.query("select user_id,reply_id,responding_to from chat_turn_request where session_id=? and request_key=?",
                rs -> {
                    if (!rs.next()) return null;
                    var user = messages.findById(rs.getObject("user_id", UUID.class)).orElseThrow();
                    if (!content.equals(user.getContent()) ||
                            !java.util.Objects.equals(respondingTo, rs.getObject("responding_to", UUID.class))) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT");
                    }
                    return new Turn(user, messages.findById(rs.getObject("reply_id", UUID.class)).orElseThrow());
                }, id, key);
    }

    record Turn(ConsultationMessage user, ConsultationMessage reply) {}
}
