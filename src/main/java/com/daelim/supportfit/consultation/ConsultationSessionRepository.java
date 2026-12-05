package com.daelim.supportfit.consultation;

import java.util.UUID;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ConsultationSessionRepository extends JpaRepository<ConsultationSession, UUID> {
    Optional<ConsultationSession> findByTokenHash(String tokenHash);

    @Modifying
    @Query("delete from ConsultationSession s where s.id = :id")
    int removeSession(UUID id);

    @Modifying
    @Query("delete from ConsultationSession s where s.expiresAt <= :cutoff")
    int removeExpired(Instant cutoff);
}
