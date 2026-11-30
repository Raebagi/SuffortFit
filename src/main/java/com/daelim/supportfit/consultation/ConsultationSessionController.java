package com.daelim.supportfit.consultation;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sessions")
public class ConsultationSessionController {
    private static final Pattern BEARER = Pattern.compile("(?i:Bearer) +([A-Za-z0-9_-]{43})");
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

    @GetMapping("/{id}")
    public ResponseEntity<ConsultationSessionService.SessionDetails> get(@PathVariable UUID id,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, defaultValue = "") String authorization) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(sessions.get(id, bearerToken(authorization)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, defaultValue = "") String authorization) {
        sessions.delete(id, bearerToken(authorization));
        return ResponseEntity.noContent().build();
    }

    private String bearerToken(String authorization) {
        var bearer = BEARER.matcher(authorization);
        if (!bearer.matches()) {
            throw new ConsultationSessionService.InvalidSessionException();
        }
        return bearer.group(1);
    }

    public record Consent(@NotBlank String privacyVersion, @NotNull Boolean accepted) {}

    public record SessionResponse(UUID sessionId, String sessionToken, String status,
                                  int profileVersion, Instant expiresAt) {
        @Override
        public String toString() {
            return "SessionResponse[sessionId=" + sessionId + "]";
        }
    }
}
