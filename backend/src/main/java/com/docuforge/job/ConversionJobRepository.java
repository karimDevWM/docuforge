package com.docuforge.job;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence for {@link ConversionJob}. */
public interface ConversionJobRepository extends JpaRepository<ConversionJob, UUID> {

    /**
     * Jobs past their TTL that may still hold files, oldest first.
     *
     * <p>Backs the retention purge. Bounded by {@link Limit} so a sweep after an outage processes
     * a batch rather than loading every stale job into memory at once.
     */
    @Query("select j from ConversionJob j where j.expiresAt <= :now and j.status <> "
            + "com.docuforge.job.JobStatus.EXPIRED order by j.expiresAt asc")
    List<ConversionJob> findExpired(@Param("now") Instant now, Limit limit);

    /** Pending work, oldest first. */
    @Query("select j from ConversionJob j where j.status = com.docuforge.job.JobStatus.PENDING "
            + "order by j.createdAt asc")
    List<ConversionJob> findPending(Limit limit);

    long countByStatus(JobStatus status);
}
