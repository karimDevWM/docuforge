package com.docuforge.web;

import java.time.Duration;
import java.util.List;

import com.docuforge.job.DocumentFormat;
import com.docuforge.job.FormatPair;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * What the service publishes about itself.
 *
 * <p>A dedicated record with exactly these four fields, never a serialised configuration object, so
 * a new property cannot reach an unauthenticated response by accident.
 *
 * @param retentionTtl ISO-8601, such as {@code PT1H}. A string because Jackson would otherwise write
 *     a {@link Duration} as a number of seconds
 */
public record CapabilitiesResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ConversionPair> formatPairs,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long maxUploadBytes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String retentionTtl,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean ocrAvailable) {

    /** Kept separate from the domain type so that moving the latter (#7) cannot change the API. */
    public record ConversionPair(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            DocumentFormat source,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            DocumentFormat target) {}

    public static CapabilitiesResponse of(
            List<FormatPair> pairs, long maxUploadBytes, Duration retentionTtl, boolean ocrAvailable) {
        List<ConversionPair> published = pairs.stream()
                .map(pair -> new ConversionPair(pair.source(), pair.target()))
                .toList();
        return new CapabilitiesResponse(published, maxUploadBytes, retentionTtl.toString(), ocrAvailable);
    }
}
