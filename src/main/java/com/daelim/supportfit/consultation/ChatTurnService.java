package com.daelim.supportfit.consultation;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ChatTurnService {
    private final ConsultationSessionService sessions;
    private final ChatMessages messages;
    private final LocalFollowUp assistant;
    private final EntityManager entities;

    ChatTurnService(ConsultationSessionService sessions, ChatMessages messages, LocalFollowUp assistant,
            EntityManager entities) {
        this.sessions = sessions;
        this.messages = messages;
        this.assistant = assistant;
        this.entities = entities;
    }

    @Transactional
    public Turn send(UUID id, String token, String content) {
        var session = sessions.requireOwnedSession(id, token);
        entities.lock(session, LockModeType.PESSIMISTIC_WRITE);
        var history = messages.findBySessionOrderByCreatedAtAscIdAsc(session);
        var time = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (!history.isEmpty()) {
            var previous = history.get(history.size() - 1).getCreatedAt();
            if (!time.isAfter(previous)) time = previous.plus(1, ChronoUnit.MICROS);
        }
        var user = ConsultationMessage.userInput(session, content, time);
        var reply = ConsultationMessage.reply(session, assistant.next(history, content), time.plus(1, ChronoUnit.MICROS));
        user.markProcessed();
        return new Turn(messages.save(user), messages.save(reply));
    }

    record Turn(ConsultationMessage user, ConsultationMessage reply) {}
}
