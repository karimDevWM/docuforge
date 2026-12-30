package com.docuforge.job;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Append-only audit trail for retention. Nothing here updates or deletes. */
public interface RetentionEventRepository extends JpaRepository<RetentionEvent, Long> {

    List<RetentionEvent> findByJobIdOrderByOccurredAtAsc(UUID jobId);

    long countByJobIdAndAction(UUID jobId, RetentionEvent.Action action);
}
