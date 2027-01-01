package com.docuforge.job;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The lifecycle of a conversion job, and the only transitions it may make.
 *
 * <p>The transition table lives here rather than in the service so that the rule is readable in
 * one place and testable without a Spring context. {@link ConversionJobService} is the only class
 * permitted to apply a transition (CLAUDE.md §3); this type decides whether one is legal.
 *
 * <pre>
 *   PENDING ──► RUNNING ──► SUCCEEDED ──┐
 *      │           │                    │
 *      │           ├──► FAILED ─────────┤
 *      │           │                    ├──► EXPIRED
 *      ├──► REJECTED ───────────────────┘
 * </pre>
 *
 * <p>{@code REJECTED} is reachable directly from {@code PENDING} because validation can refuse a
 * document before any engine runs. {@code EXPIRED} is reachable from every terminal state, and
 * from {@code PENDING} for a job abandoned before it ever started.
 */
public enum JobStatus {
    PENDING,
    RUNNING,
    SUCCEEDED,
    FAILED,
    REJECTED,
    EXPIRED;

    private static final Map<JobStatus, Set<JobStatus>> ALLOWED = Map.of(
            PENDING, EnumSet.of(RUNNING, REJECTED, EXPIRED),
            RUNNING, EnumSet.of(SUCCEEDED, FAILED, EXPIRED),
            SUCCEEDED, EnumSet.of(EXPIRED),
            FAILED, EnumSet.of(EXPIRED),
            REJECTED, EnumSet.of(EXPIRED),
            EXPIRED, Collections.emptySet());

    /** Whether this status may move to {@code next}. A status never transitions to itself. */
    public boolean canTransitionTo(JobStatus next) {
        return ALLOWED.get(this).contains(next);
    }

    /** The statuses this one may move to. Never null; empty for {@link #EXPIRED}. */
    public Set<JobStatus> allowedNext() {
        return Collections.unmodifiableSet(ALLOWED.get(this));
    }

    /** Whether the job has finished, successfully or not. {@link #EXPIRED} is not terminal work. */
    public boolean isTerminal() {
        return this == SUCCEEDED || this == FAILED || this == REJECTED;
    }

    /** Whether the job may still hold files on disk, and so is a candidate for the purge. */
    public boolean mayHoldFiles() {
        return this != EXPIRED;
    }
}
