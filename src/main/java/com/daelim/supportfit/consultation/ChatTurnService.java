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
    private final NoticeQuestions questions;
    private final GuidedFollowUp followUp;
    private final ChatSendLimit sendLimit;
    private final SupportConversation conversation;

    ChatTurnService(ConsultationSessionService sessions, ChatMessages messages, LocalFollowUp assistant,
            EntityManager entities, ChatAgeProfile ageProfile, JdbcTemplate jdbc, NoticeQuestions questions, ChatSendLimit sendLimit,
            GuidedFollowUp followUp, SupportConversation conversation) {
        this.conversation = conversation;
        this.followUp = followUp;
        this.sendLimit = sendLimit;
        this.questions = questions;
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

    @Transactional(noRollbackFor = ProcessingTimeout.class)
    public Turn send(UUID id, String token, String content, UUID respondingTo, UUID key) {
        var session = sessions.requireOwnedSession(id, token);
        entities.refresh(session, LockModeType.PESSIMISTIC_WRITE);
        var previous = key == null ? null : replay(id, key, content, respondingTo);
        if (previous != null && previous.reply() != null) return previous;
        sendLimit.reserve(id, Instant.now());
        var history = messages.findBySessionOrderByCreatedAtAscIdAsc(session);
        if (previous != null) {
            var latest = history.remove(history.size() - 1);
            if (!latest.getId().equals(previous.user().getId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "대화가 변경되었습니다.");
            }
        }
        boolean housingAnswered = Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists(select 1 from profile_fact where session_id=? and field_key='housingType')",Boolean.class,id));
        HousingAnswer housing = null;
        var last = history.isEmpty() ? null : history.get(history.size() - 1);
        if (respondingTo != null && last != null && last.guided() != null) {
            if (!last.getId().equals(respondingTo) || !last.guided().choices().contains(content)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "질문 상태가 변경되었습니다.");
            }
        } else if (respondingTo != null) {
            if (housingAnswered || last == null || !last.getId().equals(respondingTo) || HousingAnswer.choices(last).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "질문 상태가 변경되었습니다.");
            }
            housing = HousingAnswer.parse(content);
        } else if (!housingAnswered && last != null && !HousingAnswer.choices(last).isEmpty()) {
            housing = HousingAnswer.fromChat(content);
        }
        var time = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (!history.isEmpty()) {
            var lastTime = history.get(history.size() - 1).getCreatedAt();
            if (!time.isAfter(lastTime)) time = lastTime.plus(1, ChronoUnit.MICROS);
        }
        var user = previous == null ? ConsultationMessage.userInput(session, content, time) : previous.user();
        String answer;
        boolean modelUnavailable;
        GuidedFollowUp.Reply guided;
        var introduction = SelfIntroduction.read(user.getContent());
        UUID noticeVersionId = null;
        try (var deadline = new ModelDeadline(java.time.Duration.ofSeconds(14))) {
            var profile = ageProfile.summary(id, token);
            var topic = housing == null && respondingTo == null ? CandidateRequest.topic(user.getContent()) : null;
            boolean recommend = topic != null || housing == null && CandidateRequest.matches(user.getContent())
                    && ("CONFIRMED".equals(profile.age().state())
                    || (profile.region() != null && "CONFIRMED".equals(profile.region().state())));
            guided = housing == null && !recommend ? followUp.answer(user.getContent(), history, profile) : null;
            boolean newRegion = profile.region() == null && introduction.ansan();
            boolean newYear = profile.age().state() == null && introduction.birthYear() != null;
            var guidance = housing == null && !recommend && guided == null && !newRegion && !newYear ? questions.answer(user.getContent(), history) : java.util.Optional.<NoticeQuestions.Answer>empty();
            boolean freeText = housing == null && guided == null && !newRegion && !newYear
                    && respondingTo == null && !user.getContent().startsWith("[")
                    && (guidance.isEmpty() || guidance.get().text().startsWith("어떤 공고가 궁금하세요?"));
            var generated = freeText ? conversation.reply(history, user.getContent(), profile) : java.util.Optional.<String>empty();
            if (generated.isPresent()) {
                answer = generated.get();
            } else if (housing != null) {
                answer = housing.acknowledgement();
            } else if (recommend) {
                answer = topic == null ? CandidateRequest.REPLY : topic.reply;
            } else if (guided != null) {
                answer = guided.text();
            } else if (newRegion || newYear) {
                answer = introductionPrompt(introduction, newRegion, newYear, profile);
            } else if (guidance.isPresent()) {
                answer = guidance.get().text();
                noticeVersionId = guidance.get().versionId();
            } else if (profile.region() == null || "PROPOSED".equals(profile.region().state())) {
                answer = "거주 지역을 아래에서 선택해주세요. 출생연도까지 확인하면 맞춤 공고를 찾아드릴게요.";
            } else if (profile.age().state() == null || "PROPOSED".equals(profile.age().state())) {
                answer = "태어난 해를 아래에서 확인해주세요. 건너뛰고 공고를 살펴볼 수도 있어요.";
            } else {
                answer = assistant.next(history, user.getContent(), !profile.interests().isEmpty(), housingAnswered);
            }
            modelUnavailable = deadline.unavailable();
        } catch (ProcessingTimeout timeout) {
            if (key != null && previous == null) {
                user.markFailed();
                messages.saveAndFlush(user);
                jdbc.update("insert into chat_turn_request(session_id,request_key,responding_to,user_id) values(?,?,?,?)",
                        id, key, respondingTo, user.getId());
            }
            throw timeout;
        }
        var reply = ConsultationMessage.reply(session, answer, time.plus(1, ChronoUnit.MICROS), noticeVersionId);
        if (modelUnavailable) reply.markModelUnavailable();
        if (guided != null) reply.remember(guided.state());
        user.markProcessed();
        var savedUser = messages.saveAndFlush(user);
        if (guided == null) ageProfile.propose(session, savedUser, introduction);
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
        if (previous != null) {
            messages.flush();
            jdbc.update("update chat_turn_request set reply_id=? where session_id=? and request_key=?",
                    turn.reply().getId(), id, key);
        } else if (key != null) {
            messages.flush();
            jdbc.update("insert into chat_turn_request(session_id,request_key,responding_to,user_id,reply_id) values(?,?,?,?,?)",
                    id, key, respondingTo, savedUser.getId(), turn.reply().getId());
        }
        return turn;
    }

    private String introductionPrompt(SelfIntroduction info, boolean newRegion, boolean newYear,
                                      ChatAgeProfile.Summary profile) {
        boolean needsRegion = profile.region() == null || "PROPOSED".equals(profile.region().state());
        if (newYear) {
            String year = info.birthYear() + "년생";
            if (newRegion) return "안산시에 사는 " + year + "으로 이해했어요. 거주지부터 확인해주세요. 출생연도는 미리 채워둘게요.";
            if (needsRegion) return year + "으로 이해했어요. 먼저 현재 거주지를 선택해주세요.";
            return year + "이 맞나요? 아래에서 확인하면 조건에 맞는 공고를 찾아볼게요.";
        }
        return "안산시에 거주한다고 이해했어요. 현재 거주지가 맞는지 아래에서 확인해주세요.";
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
                    var replyId = rs.getObject("reply_id", UUID.class);
                    return new Turn(user, replyId == null ? null : messages.findById(replyId).orElseThrow());
                }, id, key);
    }

    record Turn(ConsultationMessage user, ConsultationMessage reply) {}
}
