package com.daelim.supportfit.consultation;

import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class ExpiredSessionCleanup {
    private final ConsultationSessionRepository sessions;

    ExpiredSessionCleanup(ConsultationSessionRepository sessions) {
        this.sessions = sessions;
    }

    @Scheduled(fixedDelayString = "PT1H")
    @Transactional
    public void deleteExpiredSessions() {
        sessions.removeExpired(Instant.now());
    }
}
