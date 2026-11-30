package com.daelim.supportfit.consultation;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ChatMessages extends JpaRepository<ConsultationMessage, UUID> {
    List<ConsultationMessage> findBySessionOrderByCreatedAtAscIdAsc(ConsultationSession session);
}
