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

    public record CreatedSession(UUID sessionId, String sessionToken, int profileVersion, Instant expiresAt) {
        @Override
        public String toString() {
            return "CreatedSession[sessionId=" + sessionId + "]";
        }
    }

    public static class ConsentRequiredException extends RuntimeException {}
}
