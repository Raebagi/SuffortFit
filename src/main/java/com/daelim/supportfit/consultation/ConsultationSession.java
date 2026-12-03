package com.daelim.supportfit.consultation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "consultation_session")
public class ConsultationSession {
    private static final Duration LIFETIME = Duration.ofHours(24);

    @Id
    private UUID id;

    @Column(name = "token_hash", nullable = false, unique = true, updatable = false)
    private String tokenHash;

    @Column(name = "privacy_version", nullable = false, updatable = false)
    private String privacyVersion;

    @Column(name = "profile_version", nullable = false)
    private int profileVersion;

    @Column(name = "consented_at", nullable = false, updatable = false)
    private Instant consentedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    protected ConsultationSession() {
        // JPA uses this constructor when loading a stored session.
    }

    public ConsultationSession(String tokenHash, String privacyVersion, Instant consentedAt) {
        if (tokenHash == null || tokenHash.isBlank() || privacyVersion == null || privacyVersion.isBlank()) {
            throw new IllegalArgumentException("Token hash and privacy version are required");
        }
        this.id = UUID.randomUUID();
        this.tokenHash = tokenHash;
        this.privacyVersion = privacyVersion;
        this.profileVersion = 1;
        this.consentedAt = Objects.requireNonNull(consentedAt);
        this.createdAt = consentedAt;
        this.expiresAt = createdAt.plus(LIFETIME);
    }

    public UUID getId() {
        return id;
    }

    public int getProfileVersion() {
        return profileVersion;
    }

    void advanceProfileVersion() { profileVersion++; }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isExpiredAt(Instant time) {
        return !time.isBefore(expiresAt);
    }
}
