package com.daelim.supportfit.consultation;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsultationSessionRepository extends JpaRepository<ConsultationSession, UUID> {
}
