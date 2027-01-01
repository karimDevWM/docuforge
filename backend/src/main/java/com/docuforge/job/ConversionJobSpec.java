package com.docuforge.job;

import java.util.Objects;

/**
 * What the caller asked for, before a job exists.
 *
 * <p>Groups the five request-shaped fields so {@link ConversionJob}'s constructor takes a request
 * and its two timestamps rather than eight positional arguments — which is also where the
 * compiler stops helping, since consecutive same-typed parameters are easy to transpose.
 *
 * @param sourceFormat format detected from the uploaded bytes, never from a filename (threat T5)
 * @param targetFormat format the caller wants
 * @param sourceBytes size of the upload, used for quotas and metrics
 * @param sourceRef opaque storage key this service generated; never a user-supplied name
 * @param ocrRequested whether the caller opted into the slower OCR path for a scanned PDF
 */
public record ConversionJobSpec(
        DocumentFormat sourceFormat,
        DocumentFormat targetFormat,
        long sourceBytes,
        String sourceRef,
        boolean ocrRequested) {

    public ConversionJobSpec {
        Objects.requireNonNull(sourceFormat, "sourceFormat");
        Objects.requireNonNull(targetFormat, "targetFormat");
        Objects.requireNonNull(sourceRef, "sourceRef");
        if (sourceFormat == targetFormat) {
            throw new IllegalArgumentException("source and target format must differ");
        }
        if (sourceBytes < 0) {
            throw new IllegalArgumentException("sourceBytes must not be negative");
        }
    }
}
