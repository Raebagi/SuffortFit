package com.daelim.supportfit.consultation;

import java.util.UUID;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsultationSessionRepository extends JpaRepository<ConsultationSession, UUID> {
    Optional<ConsultationSession> findByTokenHash(String tokenHash);
}
