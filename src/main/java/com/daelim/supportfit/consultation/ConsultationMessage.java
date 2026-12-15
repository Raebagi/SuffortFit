package com.daelim.supportfit.consultation;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "message")
public class ConsultationMessage {
    public enum Role { USER, ASSISTANT }
    public enum ProcessingStatus { PENDING, SUCCEEDED, FAILED }

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private ConsultationSession session;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Role role;

    @Column(nullable = false, updatable = false, length = 2000)
    private String content;

    @Column(name = "notice_version_id", updatable = false)
    private UUID noticeVersionId;

    @Convert(converter = GuidedState.Codec.class)
    @Column(name = "guided_state", updatable = false, columnDefinition = "text")
    private GuidedState guided;

    @Column(name = "model_unavailable", nullable = false, updatable = false)
    private boolean modelUnavailable;

    void markModelUnavailable() { modelUnavailable = true; }
    boolean modelUnavailable() { return modelUnavailable; }

    GuidedState guided() { return guided; }
    void remember(GuidedState state) { guided = state; }

    public UUID getNoticeVersionId() { return noticeVersionId; }

    @Enumerated(EnumType.STRING)
    @Column(name = "processing_status", nullable = false)
    private ProcessingStatus processingStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ConsultationMessage() {}

    public static ConsultationMessage userInput(ConsultationSession session, String content, Instant createdAt) {
        return create(session, content, createdAt, Role.USER, ProcessingStatus.PENDING);
    }

    static ConsultationMessage reply(ConsultationSession session, String content, Instant createdAt) {
        return reply(session, content, createdAt, null);
    }

    static ConsultationMessage reply(ConsultationSession session, String content, Instant createdAt, UUID noticeVersionId) {
        var reply = create(session, content, createdAt, Role.ASSISTANT, ProcessingStatus.SUCCEEDED);
        reply.noticeVersionId = noticeVersionId;
        return reply;
    }

    void markFailed() {
        processingStatus = ProcessingStatus.FAILED;
    }

    void markProcessed() {
        processingStatus = ProcessingStatus.SUCCEEDED;
    }

    private static ConsultationMessage create(ConsultationSession session, String content, Instant createdAt,
            Role role, ProcessingStatus status) {
        if (content == null || content.isBlank() || content.length() > 2000) {
            throw new IllegalArgumentException("메시지는 공백을 제외한 내용을 포함하고 2000자 이하여야 합니다.");
        }
        var message = new ConsultationMessage();
        message.id = UUID.randomUUID();
        message.session = Objects.requireNonNull(session);
        message.content = content;
        message.createdAt = Objects.requireNonNull(createdAt);
        message.role = role;
        message.processingStatus = status;
        return message;
    }

    public Instant getCreatedAt() { return createdAt; }

    public UUID getId() { return id; }
    public String getContent() { return content; }
    public Role getRole() { return role; }
    public ProcessingStatus getProcessingStatus() { return processingStatus; }
}
