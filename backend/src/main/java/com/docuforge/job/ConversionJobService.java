package com.docuforge.job;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.docuforge.common.ErrorCode;
import com.docuforge.common.ResourceNotFoundException;

/**
 * The single place a job's status changes.
 *
 * <p>CLAUDE.md §3 makes this a hard architectural rule, and it is the reason the mutators on
 * {@link ConversionJob} are package-private. Scattering transitions across controllers and
 * workers is how a state machine quietly stops being one — a job ends up RUNNING with a result,
 * or SUCCEEDED with no {@code finishedAt}, and nobody can say which code path did it.
 *
 * <p>Every log line here carries the job id and nothing else. No filename, no byte content
 * (CLAUDE.md §4).
 */
@Service
public class ConversionJobService {

    private static final Logger log = LoggerFactory.getLogger(ConversionJobService.class);

    /** How many expired jobs one purge sweep will claim. Keeps a backlog from exhausting memory. */
    private static final int PURGE_BATCH = 200;

    private final ConversionJobRepository jobs;
    private final RetentionEventRepository retentionEvents;
    private final Clock clock;
    private final Duration retentionTtl;

    public ConversionJobService(
            ConversionJobRepository jobs,
            RetentionEventRepository retentionEvents,
            Clock clock,
            @Value("${docuforge.retention.ttl:PT1H}") Duration retentionTtl) {
        this.jobs = jobs;
        this.retentionEvents = retentionEvents;
        this.clock = clock;
        this.retentionTtl = retentionTtl;
    }

    /** Registers a new job in {@link JobStatus#PENDING}. */
    @Transactional
    public ConversionJob create(ConversionJobSpec spec) {
        Instant now = clock.instant();
        ConversionJob job = new ConversionJob(UUID.randomUUID(), spec, now, now.plus(retentionTtl));
        ConversionJob saved = jobs.save(job);
        log.info(
                "job created: id={} {}->{} bytes={}",
                saved.id(),
                spec.sourceFormat(),
                spec.targetFormat(),
                spec.sourceBytes());
        return saved;
    }

    @Transactional(readOnly = true)
    public ConversionJob require(UUID id) {
        return jobs.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.JOB_NOT_FOUND, "No such job."));
    }

    @Transactional
    public ConversionJob markRunning(UUID id) {
        return transition(id, JobStatus.RUNNING);
    }

    /** Records a successful conversion and its output. */
    @Transactional
    public ConversionJob markSucceeded(UUID id, String resultRef, long resultBytes) {
        ConversionJob job = require(id);
        job.recordResult(resultRef, resultBytes);
        job.applyStatus(JobStatus.SUCCEEDED, clock.instant());
        log.info("job succeeded: id={} resultBytes={}", id, resultBytes);
        return job;
    }

    /** Records a conversion that was attempted and failed. */
    @Transactional
    public ConversionJob markFailed(UUID id, ErrorCode errorCode) {
        ConversionJob job = require(id);
        job.recordError(errorCode.slug());
        job.applyStatus(JobStatus.FAILED, clock.instant());
        log.warn("job failed: id={} code={}", id, errorCode.slug());
        return job;
    }

    /** Records a document refused before any engine ran. */
    @Transactional
    public ConversionJob markRejected(UUID id, ErrorCode errorCode) {
        ConversionJob job = require(id);
        job.recordError(errorCode.slug());
        job.applyStatus(JobStatus.REJECTED, clock.instant());
        log.warn("job rejected: id={} code={}", id, errorCode.slug());
        return job;
    }

    /**
     * Marks a job expired and writes its audit rows.
     *
     * <p>Deleting the bytes is {@code FileStore}'s job (#8); this records that it is to happen and
     * that the job no longer refers to anything. The audit row is written even for a job that held
     * no result, so the trail has an entry for every expiry.
     */
    @Transactional
    public ConversionJob markExpired(UUID id) {
        ConversionJob job = require(id);
        Instant now = clock.instant();
        boolean hadResult = job.resultRef().isPresent();

        job.clearStoredRefs();
        job.applyStatus(JobStatus.EXPIRED, now);

        retentionEvents.save(new RetentionEvent(id, RetentionEvent.Action.SOURCE_DELETED, now, null));
        if (hadResult) {
            retentionEvents.save(new RetentionEvent(id, RetentionEvent.Action.RESULT_DELETED, now, null));
        }
        retentionEvents.save(new RetentionEvent(id, RetentionEvent.Action.JOB_EXPIRED, now, null));

        log.info("job expired: id={} hadResult={}", id, hadResult);
        return job;
    }

    /** Jobs past their TTL that still hold files, oldest first. */
    @Transactional(readOnly = true)
    public List<ConversionJob> findExpiredCandidates() {
        return jobs.findExpired(clock.instant(), Limit.of(PURGE_BATCH));
    }

    @Transactional(readOnly = true)
    public List<ConversionJob> findPending(int max) {
        return jobs.findPending(Limit.of(max));
    }

    private ConversionJob transition(UUID id, JobStatus next) {
        ConversionJob job = require(id);
        JobStatus from = job.status();
        job.applyStatus(next, clock.instant());
        log.info("job transition: id={} {}->{}", id, from, next);
        return job;
    }
}
