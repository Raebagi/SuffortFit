package com.daelim.supportfit.consultation;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sessions")
public class ConsultationSessionController {
    private final ConsultationSessionService sessions;

    public ConsultationSessionController(ConsultationSessionService sessions) {
        this.sessions = sessions;
    }

    @PostMapping
    public ResponseEntity<SessionResponse> create(@Valid @RequestBody CreateRequest request) {
        Consent consent = request.consent();
        var created = sessions.create(consent.accepted(), consent.privacyVersion());
        var body = new SessionResponse(created.sessionId(), created.sessionToken(), "ACTIVE",
                created.profileVersion(), created.expiresAt());
        return ResponseEntity.created(URI.create("/api/v1/sessions/" + created.sessionId()))
                .cacheControl(CacheControl.noStore()).body(body);
    }

    public record CreateRequest(@NotNull @Valid Consent consent) {}

    public record Consent(@NotBlank String privacyVersion, @NotNull Boolean accepted) {}

    public record SessionResponse(UUID sessionId, String sessionToken, String status,
                                  int profileVersion, Instant expiresAt) {
        @Override
        public String toString() {
            return "SessionResponse[sessionId=" + sessionId + "]";
        }
    }
}
