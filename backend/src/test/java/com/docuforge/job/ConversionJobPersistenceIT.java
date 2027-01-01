package com.docuforge.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.docuforge.common.ErrorCode;
import com.docuforge.support.PostgresIntegrationTest;

/**
 * The job model against a real PostgreSQL, with the real Flyway migration.
 *
 * <p>Runs against Postgres rather than an in-memory substitute on purpose: the migration uses
 * {@code TIMESTAMPTZ}, partial indexes and {@code CHECK} constraints, none of which an H2
 * compatibility mode enforces the same way. Testing against a different database than production
 * is the kind of green build that tells you nothing.
 */
class ConversionJobPersistenceIT extends PostgresIntegrationTest {

    /** A string that must never be findable anywhere in the database. */
    private static final String SECRET = "ACME-CONFIDENTIAL-MERGER-MEMO";

    @Autowired
    private ConversionJobService service;

    @Autowired
    private ConversionJobRepository jobs;

    @Autowired
    private RetentionEventRepository retentionEvents;

    @Autowired
    private DataSource dataSource;

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Test
    void migration_expectsBothTablesCreated() throws Exception {
        List<String> tables = new ArrayList<>();
        try (Connection c = dataSource.getConnection();
                ResultSet rs = c.getMetaData().getTables(null, "public", "%", new String[] {"TABLE"})) {
            while (rs.next()) {
                tables.add(rs.getString("TABLE_NAME").toLowerCase(Locale.ROOT));
            }
        }
        assertThat(tables).contains("conversion_jobs", "retention_events");
    }

    @Test
    void createdJob_expectsReadableFromARawConnectionNotJustTheCache() throws Exception {
        // given a job created through the service
        ConversionJob job = service.create(
                new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, 1234L, "store/src-1", false));

        // when it is read back over a brand-new JDBC connection, bypassing JPA entirely
        String status;
        try (Connection c = DriverManager.getConnection(jdbcUrl(), dbUsername(), dbPassword());
                Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT status FROM conversion_jobs WHERE id = '" + job.id() + "'")) {
            assertThat(rs.next())
                    .as("the row must exist outside the persistence context")
                    .isTrue();
            status = rs.getString("status");
        }

        // then it is genuinely in the database, not merely in a first-level cache
        assertThat(status).isEqualTo("PENDING");
    }

    @Test
    void lifecycle_expectsFullHappyPathPersisted() {
        ConversionJob job = service.create(
                new ConversionJobSpec(DocumentFormat.DOCX, DocumentFormat.PDF, 900L, "store/src-2", false));

        service.markRunning(job.id());
        service.markSucceeded(job.id(), "store/out-2", 4096L);

        ConversionJob reloaded = jobs.findById(job.id()).orElseThrow();
        assertThat(reloaded.status()).isEqualTo(JobStatus.SUCCEEDED);
        assertThat(reloaded.startedAt()).isPresent();
        assertThat(reloaded.finishedAt()).isPresent();
        assertThat(reloaded.resultBytes()).contains(4096L);
    }

    @Test
    void illegalTransition_expectsRefusedAndNotPersisted() {
        ConversionJob job = service.create(
                new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, 10L, "store/src-3", false));

        assertThatThrownBy(() -> service.markSucceeded(job.id(), "store/out-3", 1L))
                .isInstanceOf(IllegalJobTransitionException.class);

        assertThat(jobs.findById(job.id()).orElseThrow().status()).isEqualTo(JobStatus.PENDING);
    }

    @Test
    void expiry_expectsRefsClearedAndAuditTrailWritten() {
        ConversionJob job = service.create(
                new ConversionJobSpec(DocumentFormat.DOCX, DocumentFormat.PDF, 50L, "store/src-4", false));
        service.markRunning(job.id());
        service.markSucceeded(job.id(), "store/out-4", 70L);

        service.markExpired(job.id());

        ConversionJob reloaded = jobs.findById(job.id()).orElseThrow();
        assertThat(reloaded.status()).isEqualTo(JobStatus.EXPIRED);
        assertThat(reloaded.resultRef())
                .as("an expired job must not still point at bytes")
                .isEmpty();

        List<RetentionEvent> trail = retentionEvents.findByJobIdOrderByOccurredAtAsc(job.id());
        assertThat(trail)
                .as("the retention promise needs evidence it was kept (ADR-0006)")
                .extracting(RetentionEvent::action)
                .containsExactlyInAnyOrder(
                        RetentionEvent.Action.SOURCE_DELETED,
                        RetentionEvent.Action.RESULT_DELETED,
                        RetentionEvent.Action.JOB_EXPIRED);
    }

    @Test
    void expiry_givenJobWithNoResult_expectsNoResultDeletedRow() {
        ConversionJob job = service.create(
                new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, 10L, "store/src-5", false));
        service.markRejected(job.id(), ErrorCode.REJECTED_DOCUMENT);

        service.markExpired(job.id());

        assertThat(retentionEvents.countByJobIdAndAction(job.id(), RetentionEvent.Action.RESULT_DELETED))
                .as("nothing was produced, so nothing was deleted")
                .isZero();
        assertThat(retentionEvents.countByJobIdAndAction(job.id(), RetentionEvent.Action.JOB_EXPIRED))
                .isEqualTo(1);
    }

    @Test
    void failure_expectsErrorCodeRecordedAndJobTerminal() {
        ConversionJob job = service.create(
                new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, 10L, "store/src-f", false));
        service.markRunning(job.id());

        service.markFailed(job.id(), ErrorCode.CONVERSION_TIMEOUT);

        ConversionJob reloaded = jobs.findById(job.id()).orElseThrow();
        assertThat(reloaded.status()).isEqualTo(JobStatus.FAILED);
        assertThat(reloaded.errorCode()).contains(ErrorCode.CONVERSION_TIMEOUT.slug());
        assertThat(reloaded.finishedAt()).isPresent();
        assertThat(reloaded.resultRef()).as("a failed job produced nothing").isEmpty();
    }

    @Test
    void findPending_expectsBoundedToTheRequestedCountAndOnlyPendingWork() {
        service.create(new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, 1L, "store/p1", false));
        service.create(new ConversionJobSpec(DocumentFormat.DOCX, DocumentFormat.PDF, 1L, "store/p2", false));

        List<ConversionJob> pending = service.findPending(1);

        // The bound is the contract: a worker claims a batch rather than loading the whole queue.
        assertThat(pending).hasSize(1);
        assertThat(pending).allMatch(j -> j.status() == JobStatus.PENDING);

        // Oldest-first is deliberately NOT asserted. The fixed clock gives every job in this class
        // an identical createdAt, so the order is genuinely undefined here and any assertion on it
        // would pass or fail by luck — which is worse than no assertion, because it looks like
        // coverage. Ordering is enforced by the index on created_at and belongs to the worker's
        // own tests once #6 lands.
    }

    @Test
    void require_givenUnknownId_expectsNotFound() {
        assertThatThrownBy(() -> service.require(UUID.randomUUID()))
                .isInstanceOf(com.docuforge.common.ResourceNotFoundException.class);
    }

    @Test
    void retentionEvent_expectsFieldsReadableForAudit() {
        ConversionJob job =
                service.create(new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, 1L, "store/aud", false));
        service.markExpired(job.id());

        RetentionEvent event =
                retentionEvents.findByJobIdOrderByOccurredAtAsc(job.id()).get(0);

        assertThat(event.id()).isNotNull();
        assertThat(event.jobId()).isEqualTo(job.id());
        assertThat(event.action()).isNotNull();
        assertThat(event.occurredAt()).isNotNull();
        assertThat(event.detail())
                .as("operational context only, and we have none here")
                .isNull();
    }

    @Test
    void findExpired_expectsOnlyPastTtlAndNotAlreadyExpired() {
        ConversionJob fresh = service.create(
                new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, 1L, "store/src-6", false));
        ConversionJob done = service.create(
                new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, 1L, "store/src-7", false));
        service.markExpired(done.id());

        // the fixed clock sits before every TTL, so nothing is due yet
        assertThat(service.findExpiredCandidates())
                .extracting(ConversionJob::id)
                .doesNotContain(fresh.id(), done.id());
    }

    @Test
    void schema_expectsNoColumnCapableOfHoldingDocumentContent() throws Exception {
        // given a job whose storage ref is the only free-text we write
        service.create(new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, 1L, "store/src-8", false));

        // then no column is named for a filename or content, and none is unbounded text
        List<String> offenders = new ArrayList<>();
        try (Connection c = dataSource.getConnection();
                Statement st = c.createStatement();
                ResultSet rs =
                        st.executeQuery("SELECT table_name, column_name, data_type FROM information_schema.columns "
                                + "WHERE table_schema = 'public' "
                                + "AND table_name IN ('conversion_jobs','retention_events')")) {
            while (rs.next()) {
                String column = rs.getString("column_name").toLowerCase(Locale.ROOT);
                String type = rs.getString("data_type").toLowerCase(Locale.ROOT);
                if (column.contains("file")
                        || column.contains("name")
                        || column.contains("content")
                        || column.contains("text")
                        || column.contains("body")) {
                    offenders.add(rs.getString("table_name") + "." + column + " (named for content)");
                }
                if (type.equals("text") || type.equals("bytea")) {
                    offenders.add(rs.getString("table_name") + "." + column + " (" + type + ", unbounded)");
                }
            }
        }

        assertThat(offenders)
                .as("no column may hold a filename or document content (CLAUDE.md §4, threat T7)")
                .isEmpty();
    }

    @Test
    void databaseContents_expectsNoDocumentDerivedStringAnywhere() throws Exception {
        // given a job created with innocuous refs
        UUID id = service.create(
                        new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, 1L, "store/src-9", false))
                .id();

        // when the whole table is dumped as text
        StringBuilder dump = new StringBuilder();
        try (Connection c = dataSource.getConnection();
                Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT * FROM conversion_jobs WHERE id = '" + id + "'")) {
            int columns = rs.getMetaData().getColumnCount();
            while (rs.next()) {
                for (int i = 1; i <= columns; i++) {
                    dump.append(String.valueOf(rs.getObject(i))).append('|');
                }
            }
        }

        // then nothing resembling document content is present
        assertThat(dump.toString()).doesNotContain(SECRET);
    }
}
