package com.daelim.supportfit.consultation;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ApplicationRecords extends JpaRepository<ApplicationRecord, UUID> {
    Optional<ApplicationRecord> findBySessionIdAndProgramVersionId(UUID sessionId, UUID programVersionId);
}
