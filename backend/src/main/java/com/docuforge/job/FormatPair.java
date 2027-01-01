package com.docuforge.job;

import java.util.Objects;

/**
 * One direction the service converts in.
 *
 * <p>Lives beside {@link DocumentFormat} until the engine registry (#7) exists: {@code conversion/api}
 * may depend on nothing in this project, so it cannot name that enum yet.
 */
public record FormatPair(DocumentFormat source, DocumentFormat target) {

    /** Mirrors the {@code conversion_jobs_formats_differ} constraint, so no job could violate it. */
    public FormatPair {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(target, "target");
        if (source == target) {
            throw new IllegalArgumentException("source and target formats must differ: " + source);
        }
    }
}
