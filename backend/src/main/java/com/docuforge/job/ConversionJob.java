package com.docuforge.job;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * A single conversion, and everything the service remembers about it.
 *
 * <p><strong>No field here holds document content.</strong> Not the filename the user uploaded,
 * not extracted text, not an excerpt. {@code sourceRef} and {@code resultRef} are opaque storage
 * keys this service generates. The service promises uploads are deleted after a TTL, and that
 * promise is easiest to keep when the content was never copied into a second place (CLAUDE.md §4,
 * threat T7).
 *
 * <p>Status changes are applied only through {@link ConversionJobService}. The mutators here are
 * package-private for that reason — they are not an API, they are the service's hands.
 */
@Entity
@Table(name = "conversion_jobs")
public class ConversionJob {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_format", nullable = false, length = 16)
    private DocumentFormat sourceFormat;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_format", nullable = false, length = 16)
    private DocumentFormat targetFormat;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private JobStatus status;

    @Column(name = "source_bytes", nullable = false)
    private long sourceBytes;

    @Column(name = "result_bytes")
    private Long resultBytes;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "source_ref", nullable = false, length = 255)
    private String sourceRef;

    @Column(name = "result_ref", length = 255)
    private String resultRef;

    @Column(name = "ocr_requested", nullable = false)
    private boolean ocrRequested;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Version
    @Column(name = "optlock", nullable = false)
    private long optlock;

    /** For JPA. */
    protected ConversionJob() {
        // required by Hibernate
    }

    ConversionJob(UUID id, ConversionJobSpec spec, Instant createdAt, Instant expiresAt) {
        Objects.requireNonNull(spec, "spec");
        this.id = Objects.requireNonNull(id, "id");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        this.sourceFormat = spec.sourceFormat();
        this.targetFormat = spec.targetFormat();
        this.sourceRef = spec.sourceRef();
        this.sourceBytes = spec.sourceBytes();
        this.ocrRequested = spec.ocrRequested();
        this.status = JobStatus.PENDING;
    }

    public UUID id() {
        return id;
    }

    public DocumentFormat sourceFormat() {
        return sourceFormat;
    }

    public DocumentFormat targetFormat() {
        return targetFormat;
    }

    public JobStatus status() {
        return status;
    }

    public long sourceBytes() {
        return sourceBytes;
    }

    public Optional<Long> resultBytes() {
        return Optional.ofNullable(resultBytes);
    }

    public Optional<String> errorCode() {
        return Optional.ofNullable(errorCode);
    }

    public String sourceRef() {
        return sourceRef;
    }

    public Optional<String> resultRef() {
        return Optional.ofNullable(resultRef);
    }

    public boolean ocrRequested() {
        return ocrRequested;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Optional<Instant> startedAt() {
        return Optional.ofNullable(startedAt);
    }

    public Optional<Instant> finishedAt() {
        return Optional.ofNullable(finishedAt);
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    long optlock() {
        return optlock;
    }

    // --- mutators: package-private, driven only by ConversionJobService ---------------------

    void applyStatus(JobStatus next, Instant now) {
        if (!status.canTransitionTo(next)) {
            throw new IllegalJobTransitionException(id, status, next);
        }
        if (next == JobStatus.RUNNING) {
            this.startedAt = now;
        }
        if (next.isTerminal()) {
            this.finishedAt = now;
        }
        this.status = next;
    }

    void recordResult(String ref, long bytes) {
        this.resultRef = ref;
        this.resultBytes = bytes;
    }

    void recordError(String code) {
        this.errorCode = code;
    }

    void clearStoredRefs() {
        this.sourceRef = "";
        this.resultRef = null;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof ConversionJob job && id != null && id.equals(job.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    /** Identity and state only — never anything derived from the document. */
    @Override
    public String toString() {
        return "ConversionJob[id=%s, %s->%s, status=%s]".formatted(id, sourceFormat, targetFormat, status);
    }
}
