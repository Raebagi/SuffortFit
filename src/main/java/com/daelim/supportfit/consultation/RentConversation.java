package com.daelim.supportfit.consultation;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class RentConversation {
    record Change(int revision, String field, String value) {}
    record View(int revision, RentNoticeReview.Result result, List<ChatController.Entry> entries) {}
    private final ConsultationSessionService sessions;
    private final ChatAgeProfile profiles;
    private final RentAnswerRepository repository;
    private final ReviewSnapshots snapshots;
    private final ChatMessages messages;
    private final EntityManager entities;

    RentConversation(ConsultationSessionService sessions, ChatAgeProfile profiles, RentAnswerRepository repository,
                     ChatMessages messages, EntityManager entities, ReviewSnapshots snapshots) {
        this.snapshots = snapshots;
        this.sessions = sessions;
        this.profiles = profiles;
        this.repository = repository;
        this.messages = messages;
        this.entities = entities;
    }

    @Transactional(readOnly=true)
    public List<ReviewSnapshots.Snapshot> snapshots(UUID id, String token) {
        sessions.requireOwnedSession(id, token);
        return snapshots.list(id, RentAnswerRepository.NOTICE_VERSION);
    }

    @Transactional(readOnly=true)
    public View read(UUID id, String token) {
        var age = profiles.summary(id, token).age();
        repository.requireAvailable();
        var state = repository.load(id);
        return new View(state.revision(), RentNoticeReview.evaluate(age, state.answers()), List.of());
    }

    @Transactional
    public View change(UUID id, String token, Change change) {
        var session = sessions.requireOwnedSession(id, token);
        entities.refresh(session, LockModeType.PESSIMISTIC_WRITE);
        var age = profiles.summary(id, token).age();
        repository.requireAvailable();
        var state = repository.load(id);
        if (state.revision() != change.revision()) throw new ResponseStatusException(HttpStatus.CONFLICT);
        var a = state.answers();
        var current = RentNoticeReview.evaluate(age, a);
        String field = change.field();
        String value = change.value();
        boolean restart = "START".equals(field);
        if (!restart && (field == null || !field.equals(current.next()))) throw new ResponseStatusException(HttpStatus.CONFLICT);
        String input;
        if (restart) {
            a = new RentNoticeReview.Answers(null, false, null, null);
            input = state.revision() == 0 ? "내 정보로 조건을 확인할게요." : "답변을 처음부터 수정할게요.";
        } else if ("YEAR".equals(field)) {
            boolean skip = "SKIP".equals(value);
            if (!skip && (value == null || !value.matches("[1-9][0-9]{3}"))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            a = new RentNoticeReview.Answers(skip ? null : Integer.valueOf(value), skip, a.separateHousehold(), a.ownsHome());
            input = skip ? "출생연도 확인을 건너뛸게요." : "출생연도는 " + value + "년입니다.";
        } else {
            if (value == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            RentNoticeReview.Answer answer;
            try { answer = RentNoticeReview.Answer.valueOf(value); }
            catch (IllegalArgumentException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST); }
            boolean separate = "SEPARATE".equals(field);
            a = new RentNoticeReview.Answers(a.birthYear(), a.skipYear(), separate ? answer : a.separateHousehold(),
                    separate ? a.ownsHome() : answer);
            input = (separate ? "부모와 별도 거주" : "주택 소유") + " 여부 · " + switch (answer) {
                case YES -> "예"; case NO -> "아니요"; case UNKNOWN -> "잘 모르겠어요";
            };
        }
        var result = RentNoticeReview.evaluate(age, a);
        repository.save(id, new RentAnswerRepository.State(state.revision()+1, a));
        if (result.next() == null) snapshots.save(id, RentAnswerRepository.NOTICE_VERSION,
                state.revision()+1, age.profileVersion(), result.status(), result.reasons());
        String reply = switch (result.next() == null ? "" : result.next()) {
            case "YEAR" -> "몇 년생인가요?";
            case "SEPARATE" -> "현재 부모님과 따로 거주하나요?";
            case "OWNER" -> "본인이 소유한 주택이 있나요?";
            default -> result.status() + " · " + String.join(" ", result.reasons());
        };
        Instant now = Instant.now();
        var user = ConsultationMessage.userInput(session, "청년월세 · " + input, now);
        user.markProcessed();
        var assistant = ConsultationMessage.reply(session, "청년월세 · " + reply, now.plusMillis(1));
        messages.saveAll(List.of(user, assistant));
        return new View(state.revision()+1, result, List.of(ChatController.Entry.from(user), ChatController.Entry.from(assistant)));
    }
}
