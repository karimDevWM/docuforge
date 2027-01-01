package com.docuforge.common;

import org.springframework.http.HttpStatus;

/**
 * Every way a request can fail, with the status and stable type URI it maps to.
 *
 * <p>Clients branch on {@code type}, never on the human-readable detail, so these URIs are part of
 * the API contract: add codes freely, but do not rename or repurpose one.
 */
public enum ErrorCode {
    UNSUPPORTED_CONVERSION("unsupported-conversion", HttpStatus.UNPROCESSABLE_ENTITY, "Unsupported conversion"),
    UPLOAD_TOO_LARGE("upload-too-large", HttpStatus.PAYLOAD_TOO_LARGE, "Upload too large"),
    UNREADABLE_DOCUMENT("unreadable-document", HttpStatus.UNPROCESSABLE_ENTITY, "Document could not be read"),
    REJECTED_DOCUMENT("rejected-document", HttpStatus.UNPROCESSABLE_ENTITY, "Document rejected"),
    JOB_NOT_FOUND("job-not-found", HttpStatus.NOT_FOUND, "Job not found"),
    JOB_NOT_FINISHED("job-not-finished", HttpStatus.CONFLICT, "Job not finished"),
    JOB_EXPIRED("job-expired", HttpStatus.GONE, "Job expired"),
    CONVERSION_TIMEOUT("conversion-timeout", HttpStatus.GATEWAY_TIMEOUT, "Conversion timed out"),
    RATE_LIMITED("rate-limited", HttpStatus.TOO_MANY_REQUESTS, "Too many requests"),
    VALIDATION_FAILED("validation-failed", HttpStatus.BAD_REQUEST, "Request validation failed"),
    NOT_FOUND("not-found", HttpStatus.NOT_FOUND, "Resource not found"),
    METHOD_NOT_ALLOWED("method-not-allowed", HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed"),
    INTERNAL("internal-error", HttpStatus.INTERNAL_SERVER_ERROR, "Internal error");

    private static final String BASE_URI = "https://docuforge.dev/problems/";

    private final String slug;
    private final HttpStatus status;
    private final String title;

    ErrorCode(String slug, HttpStatus status, String title) {
        this.slug = slug;
        this.status = status;
        this.title = title;
    }

    public String type() {
        return BASE_URI + slug;
    }

    public String slug() {
        return slug;
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }
}
