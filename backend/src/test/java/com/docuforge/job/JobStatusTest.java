package com.docuforge.job;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The transition table, exhaustively.
 *
 * <p>Every pair of statuses is checked, so adding a status without deciding where it may go makes
 * a test fail rather than silently widening the machine. No Spring context (CLAUDE.md §5).
 */
class JobStatusTest {

    @ParameterizedTest
    @EnumSource(JobStatus.class)
    void allowedNext_expectsNoSelfTransition(JobStatus status) {
        assertThat(status.canTransitionTo(status))
                .as("%s should not transition to itself", status)
                .isFalse();
    }

    @ParameterizedTest
    @EnumSource(JobStatus.class)
    void allowedNext_expectsEveryStatusHasARule(JobStatus status) {
        // given any status — including one added later
        // then it must declare where it may go, even if the answer is nowhere
        assertThat(status.allowedNext()).as("%s has no transition rule", status).isNotNull();
    }

    @Test
    void transitions_expectsExactlyTheDocumentedTable() {
        // given the lifecycle in the class javadoc
        // then each status permits exactly these and nothing else
        assertThat(JobStatus.PENDING.allowedNext())
                .containsExactlyInAnyOrder(JobStatus.RUNNING, JobStatus.REJECTED, JobStatus.EXPIRED);
        assertThat(JobStatus.RUNNING.allowedNext())
                .containsExactlyInAnyOrder(JobStatus.SUCCEEDED, JobStatus.FAILED, JobStatus.EXPIRED);
        assertThat(JobStatus.SUCCEEDED.allowedNext()).containsExactly(JobStatus.EXPIRED);
        assertThat(JobStatus.FAILED.allowedNext()).containsExactly(JobStatus.EXPIRED);
        assertThat(JobStatus.REJECTED.allowedNext()).containsExactly(JobStatus.EXPIRED);
        assertThat(JobStatus.EXPIRED.allowedNext()).isEmpty();
    }

    @Test
    void expired_expectsTerminalDeadEnd() {
        // given EXPIRED is the end of the line
        for (JobStatus any : JobStatus.values()) {
            assertThat(JobStatus.EXPIRED.canTransitionTo(any))
                    .as("EXPIRED must not reach %s", any)
                    .isFalse();
        }
    }

    @Test
    void terminalStatuses_expectsOnlyFinishedWork() {
        Set<JobStatus> terminal = EnumSet.allOf(JobStatus.class).stream()
                .filter(JobStatus::isTerminal)
                .collect(java.util.stream.Collectors.toCollection(() -> EnumSet.noneOf(JobStatus.class)));

        assertThat(terminal)
                .as("EXPIRED is a disposal state, not finished work")
                .containsExactlyInAnyOrder(JobStatus.SUCCEEDED, JobStatus.FAILED, JobStatus.REJECTED);
    }

    @Test
    void mayHoldFiles_expectsEverythingButExpired() {
        for (JobStatus status : JobStatus.values()) {
            assertThat(status.mayHoldFiles()).as("%s", status).isEqualTo(status != JobStatus.EXPIRED);
        }
    }

    @Test
    void illegalTransitions_expectsRefusal() {
        // given the shortcuts a careless caller would try
        assertThat(JobStatus.PENDING.canTransitionTo(JobStatus.SUCCEEDED)).isFalse();
        assertThat(JobStatus.PENDING.canTransitionTo(JobStatus.FAILED)).isFalse();
        assertThat(JobStatus.SUCCEEDED.canTransitionTo(JobStatus.RUNNING)).isFalse();
        assertThat(JobStatus.FAILED.canTransitionTo(JobStatus.SUCCEEDED)).isFalse();
        assertThat(JobStatus.REJECTED.canTransitionTo(JobStatus.RUNNING)).isFalse();
    }
}
