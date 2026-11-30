package com.daelim.supportfit.consultation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConsultationSessionService {
    private final ConsultationSessionRepository sessions;
    private final String privacyVersion;
    private final SecureRandom random = new SecureRandom();

    public ConsultationSessionService(ConsultationSessionRepository sessions,
            @Value("${supportfit.privacy-version}") String privacyVersion) {
        this.sessions = sessions;
        this.privacyVersion = privacyVersion;
    }

    @Transactional
    public CreatedSession create(boolean accepted, String acceptedVersion) {
        if (!accepted || !privacyVersion.equals(acceptedVersion)) {
            throw new ConsentRequiredException();
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var session = sessions.save(new ConsultationSession(hash(token), privacyVersion, Instant.now()));
        return new CreatedSession(session.getId(), token, session.getProfileVersion(), session.getExpiresAt());
    }

    private static String hash(String token) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }

    @Transactional(readOnly = true)
    public SessionDetails get(UUID id, String token) {
        var session = requireOwnedSession(id, token);
        return new SessionDetails(id, "ACTIVE", session.getProfileVersion(),
                session.getCreatedAt(), session.getExpiresAt());
    }

    @Transactional
    public void delete(UUID id, String token) {
        requireOwnedSession(id, token);
        if (sessions.removeSession(id) == 0) {
            throw new InvalidSessionException();
        }
    }

    private ConsultationSession requireOwnedSession(UUID id, String token) {
        var session = sessions.findByTokenHash(hash(token))
                .filter(candidate -> !candidate.isExpiredAt(Instant.now()))
                .orElseThrow(InvalidSessionException::new);
        if (!session.getId().equals(id)) {
            throw new SessionNotFoundException();
        }
        return session;
    }

    public record SessionDetails(UUID sessionId, String status, int profileVersion,
                                 Instant createdAt, Instant expiresAt) {}

    public static class InvalidSessionException extends RuntimeException {}

    public static class SessionNotFoundException extends RuntimeException {}

    public record CreatedSession(UUID sessionId, String sessionToken, int profileVersion, Instant expiresAt) {
        @Override
        public String toString() {
            return "CreatedSession[sessionId=" + sessionId + "]";
        }
    }

    public static class ConsentRequiredException extends RuntimeException {}
}
