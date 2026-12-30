package com.docuforge.job;

import java.util.UUID;

import com.docuforge.common.DocuForgeException;
import com.docuforge.common.ErrorCode;

/**
 * A transition the lifecycle does not permit was attempted.
 *
 * <p>This is a programming error rather than something a user did, so it carries the generic
 * internal code: a client learns nothing useful from it, and the detail goes to the log.
 */
public class IllegalJobTransitionException extends DocuForgeException {

    private static final long serialVersionUID = 1L;

    public IllegalJobTransitionException(UUID jobId, JobStatus from, JobStatus to) {
        super(
                ErrorCode.INTERNAL,
                "Job %s cannot move from %s to %s (allowed: %s)".formatted(jobId, from, to, from.allowedNext()));
    }
}
