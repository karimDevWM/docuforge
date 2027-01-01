package com.docuforge.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** The entity's own invariants, without a database. */
class ConversionJobTest {

    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");

    private ConversionJob newJob() {
        return new ConversionJob(
                UUID.randomUUID(),
                new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, 4096L, "store/abc123", false),
                NOW,
                NOW.plusSeconds(3600));
    }

    @Test
    void newJob_expectsPendingWithNoTimestampsBeyondCreation() {
        ConversionJob job = newJob();

        assertThat(job.status()).isEqualTo(JobStatus.PENDING);
        assertThat(job.startedAt()).isEmpty();
        assertThat(job.finishedAt()).isEmpty();
        assertThat(job.resultRef()).isEmpty();
        assertThat(job.errorCode()).isEmpty();
    }

    @Test
    void applyStatus_givenRunning_expectsStartedAtSet() {
        ConversionJob job = newJob();

        job.applyStatus(JobStatus.RUNNING, NOW.plusSeconds(5));

        assertThat(job.startedAt()).contains(NOW.plusSeconds(5));
        assertThat(job.finishedAt()).as("running is not finished").isEmpty();
    }

    @Test
    void applyStatus_givenTerminal_expectsFinishedAtSet() {
        ConversionJob job = newJob();
        job.applyStatus(JobStatus.RUNNING, NOW.plusSeconds(1));

        job.applyStatus(JobStatus.SUCCEEDED, NOW.plusSeconds(9));

        assertThat(job.finishedAt()).contains(NOW.plusSeconds(9));
    }

    @Test
    void applyStatus_givenIllegalTransition_expectsThrowNamingBothStates() {
        ConversionJob job = newJob();

        assertThatThrownBy(() -> job.applyStatus(JobStatus.SUCCEEDED, NOW))
                .isInstanceOf(IllegalJobTransitionException.class)
                .hasMessageContaining("PENDING")
                .hasMessageContaining("SUCCEEDED");
    }

    @Test
    void applyStatus_givenIllegalTransition_expectsStateUnchanged() {
        ConversionJob job = newJob();

        assertThatThrownBy(() -> job.applyStatus(JobStatus.SUCCEEDED, NOW))
                .isInstanceOf(IllegalJobTransitionException.class);

        assertThat(job.status()).as("a refused transition must not half-apply").isEqualTo(JobStatus.PENDING);
        assertThat(job.finishedAt()).isEmpty();
    }

    @Test
    void clearStoredRefs_expectsNoRemainingPointerToStoredBytes() {
        ConversionJob job = newJob();
        job.applyStatus(JobStatus.RUNNING, NOW);
        job.recordResult("store/result999", 2048L);

        job.clearStoredRefs();

        assertThat(job.sourceRef()).isEmpty();
        assertThat(job.resultRef()).isEmpty();
    }

    @Test
    void toString_expectsNoDocumentDerivedContent() {
        // given a job whose storage ref would be embarrassing to print
        ConversionJob job = newJob();

        // then the representation carries identity and state only (CLAUDE.md §4)
        assertThat(job.toString())
                .contains("status=PENDING")
                .doesNotContain("store/abc123")
                .doesNotContain("4096");
    }
}
