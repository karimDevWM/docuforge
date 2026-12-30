package com.docuforge.job;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Append-only evidence that the retention promise was kept.
 *
 * <p>The product tells users their documents are deleted after a TTL. A promise with no record of
 * its execution is not auditable (ADR-0006), so every deletion writes a row here — and these rows
 * outlive the job they describe. Nothing updates or deletes them.
 */
@Entity
@Table(name = "retention_events")
public class RetentionEvent {

    /** What happened. Kept narrow so the audit trail cannot become a free-text log. */
    public enum Action {
        SOURCE_DELETED,
        RESULT_DELETED,
        JOB_EXPIRED,
        PURGE_FAILED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_id", nullable = false)
    private UUID jobId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Action action;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    /** Operational context only — never a filename or document content. */
    @Column(length = 255)
    private String detail;

    protected RetentionEvent() {
        // required by Hibernate
    }

    public RetentionEvent(UUID jobId, Action action, Instant occurredAt, String detail) {
        this.jobId = jobId;
        this.action = action;
        this.occurredAt = occurredAt;
        this.detail = detail;
    }

    public Long id() {
        return id;
    }

    public UUID jobId() {
        return jobId;
    }

    public Action action() {
        return action;
    }

    public Instant occurredAt() {
        return occurredAt;
    }

    public String detail() {
        return detail;
    }
}
