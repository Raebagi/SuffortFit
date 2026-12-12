package com.daelim.supportfit.consultation;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "application")
class ApplicationRecord {
    enum Status { PREPARING, SUBMITTED_BY_USER, CANCELLED }

    @Id private UUID id;
    @Column(name = "session_id", nullable = false) private UUID sessionId;
    @Column(name = "program_version_id", nullable = false) private UUID programVersionId;
    @Enumerated(EnumType.STRING) private Status status;
    private int revision;
    @Column(name = "explicitly_started", nullable = false) private boolean explicitlyStarted;

    protected ApplicationRecord() {}

    ApplicationRecord(UUID sessionId, UUID programVersionId) {
        this.id = UUID.randomUUID();
        this.sessionId = sessionId;
        this.programVersionId = programVersionId;
        this.status = Status.PREPARING;
    }

    void change(Status next) {
        if (next != status) {
            status = next;
            revision++;
        }
    }

    void startPreparation() {
        if (!explicitlyStarted || status != Status.PREPARING) {
            explicitlyStarted = true;
            status = Status.PREPARING;
            revision++;
        }
    }

    void preparationChanged() { revision++; }

    record View(Status status, int revision, boolean explicitlyStarted) {}
    View view() { return new View(status, revision, explicitlyStarted); }
}
