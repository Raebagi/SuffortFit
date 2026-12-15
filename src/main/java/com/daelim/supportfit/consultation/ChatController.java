package com.daelim.supportfit.consultation;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/chat")
public class ChatController {
    private final ConsultationSessionService sessions;
    private final ChatMessages messages;
    private final ChatTurnService turns;
    private final String version;
    private final ChatAgeProfile ageProfile;
    private final HousingProfileService housingProfile;

    public ChatController(ConsultationSessionService sessions, ChatMessages messages, ChatTurnService turns,
            ChatAgeProfile ageProfile, HousingProfileService housingProfile, @Value("${supportfit.privacy-version}") String version) {
        this.sessions = sessions;
        this.messages = messages;
        this.turns = turns;
        this.version = version;
        this.ageProfile = ageProfile;
        this.housingProfile = housingProfile;
    }

    @GetMapping("/policy")
    public String policy() { return version; }

    @GetMapping("/{id}/age")
    public ChatAgeProfile.View age(@PathVariable UUID id, @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        return ageProfile.get(id, token);
    }

    @GetMapping("/{id}/profile-summary")
    public ResponseEntity<ChatAgeProfile.Summary> summary(@PathVariable UUID id,
            @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ageProfile.summary(id, token));
    }

    @PatchMapping(value="/{id}/age", consumes=MediaType.APPLICATION_JSON_VALUE)
    public ChatAgeProfile.View reviewAge(@PathVariable UUID id, @CookieValue(value="supportfit_chat", defaultValue="") String token,
            @Valid @RequestBody ChatAgeProfile.Review change) {
        return ageProfile.review(id, token, change);
    }

    @PostMapping(value = "/sessions", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<UUID> start(@Valid @RequestBody ConsultationSessionController.CreateRequest request,
            HttpServletRequest http) {
        var consent = request.consent();
        var session = sessions.create(consent.accepted(), consent.privacyVersion());
        var cookie = ResponseCookie.from("supportfit_chat", session.sessionToken()).httpOnly(true)
                .secure(http.isSecure()).sameSite("Strict").path("/chat/" + session.sessionId()).build();
        return ResponseEntity.status(201).header(HttpHeaders.SET_COOKIE, cookie.toString())
                .cacheControl(CacheControl.noStore()).body(session.sessionId());
    }

    @Transactional(readOnly = true)
    @GetMapping("/{id}/messages")
    public List<Entry> history(@PathVariable UUID id, @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        var session = sessions.requireOwnedSession(id, token);
        return messages.findBySessionOrderByCreatedAtAscIdAsc(session).stream().map(Entry::from).toList();
    }

    @PostMapping(value="/{id}/messages", consumes=MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public TurnResponse send(@PathVariable UUID id, @CookieValue(value="supportfit_chat", defaultValue="") String token,
            @RequestHeader(value="Idempotency-Key", required=false) UUID key,
            @Valid @RequestBody Input input) {
        var turn = turns.send(id, token, input.content(), input.respondingTo(), key);
        return new TurnResponse(Entry.from(turn.user()), Entry.from(turn.reply()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void erase(@PathVariable UUID id, @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        sessions.delete(id, token);
    }

    public record Input(@NotBlank @Size(max=2000) String content, UUID respondingTo) {}
    public record HousingChange(@jakarta.validation.constraints.Min(1) int expectedProfileVersion,
                                @jakarta.validation.constraints.NotNull HousingAnswer answer) {}

    @PatchMapping(value="/{id}/housing", consumes=MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reviseHousing(@PathVariable UUID id, @CookieValue(value="supportfit_chat", defaultValue="") String token,
            @Valid @RequestBody HousingChange change) {
        housingProfile.revise(id, token, change.expectedProfileVersion(), change.answer());
    }
    public record TurnResponse(@com.fasterxml.jackson.annotation.JsonUnwrapped Entry user, Entry reply) {}
    public record CandidateFeedback(String revision, java.util.Map<String, String> answers, boolean pending) {
        static CandidateFeedback from(GuidedState state) {
            return state == null ? null : new CandidateFeedback(state.revision(), state.answers(), state.pending() != null);
        }
    }
    public record Entry(UUID id, ConsultationMessage.Role role, String content, Instant createdAt, List<String> choices, UUID noticeVersionId, CandidateFeedback feedback, String candidateUrl,
                        String candidateTitle, boolean questionPending, boolean modelUnavailable) {
        @com.fasterxml.jackson.annotation.JsonProperty("showCandidates")
        public boolean showCandidates() {
            return role == ConsultationMessage.Role.ASSISTANT && (CandidateRequest.REPLY.equals(content) || candidateTopic() != null);
        }

        @com.fasterxml.jackson.annotation.JsonProperty("candidateTopic")
        public String candidateTopic() {
            return role == ConsultationMessage.Role.ASSISTANT ? CandidateRequest.replyTopic(content) : null;
        }

        static Entry from(ConsultationMessage message) {
            var state = message.guided();
            return new Entry(message.getId(), message.getRole(), message.getContent(), message.getCreatedAt(),
                    state == null ? HousingAnswer.choices(message) : state.choices(),
                    message.getNoticeVersionId(), CandidateFeedback.from(state), state == null ? null : state.url(),
                    state == null ? null : state.title(), state != null && state.pending() != null, message.modelUnavailable());
        }
    }
}

