package com.daelim.supportfit.consultation;

import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
class OfficialReviewHistory {
    private final ConsultationSessionService sessions;
    private final ReviewSnapshots snapshots;

    OfficialReviewHistory(ConsultationSessionService sessions, ReviewSnapshots snapshots) {
        this.sessions = sessions;
        this.snapshots = snapshots;
    }

    @GetMapping("/chat/{id}/official-review-history")
    @Transactional(readOnly = true)
    ResponseEntity<List<ReviewSnapshots.Snapshot>> history(@PathVariable UUID id,
            @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        sessions.requireOwnedSession(id, token);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(snapshots.list(id, null));
    }
}
