package com.docuforge.job;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Format identification.
 *
 * <p>Media type is used only to answer a client that asks what we support, and to set a response
 * content type. It is never how an upload's format is decided — that comes from the leading bytes
 * (threat T5) — so the lookup here is deliberately strict and total.
 */
class DocumentFormatTest {

    @ParameterizedTest
    @EnumSource(DocumentFormat.class)
    void mediaType_expectsRoundTrip(DocumentFormat format) {
        assertThat(DocumentFormat.fromMediaType(format.mediaType())).contains(format);
    }

    @ParameterizedTest
    @EnumSource(DocumentFormat.class)
    void extension_expectsLowercaseAlphanumeric(DocumentFormat format) {
        assertThat(format.extension()).matches("^[a-z0-9]+$");
    }

    @Test
    void fromMediaType_expectsCaseInsensitive() {
        assertThat(DocumentFormat.fromMediaType("APPLICATION/PDF")).contains(DocumentFormat.PDF);
    }

    @Test
    void fromMediaType_givenUnknown_expectsEmptyRatherThanAGuess() {
        assertThat(DocumentFormat.fromMediaType("application/x-shockwave-flash"))
                .isEmpty();
        assertThat(DocumentFormat.fromMediaType("")).isEmpty();
    }

    @Test
    void fromMediaType_givenNull_expectsEmpty() {
        // a missing Content-Type must not become a NullPointerException deep in the upload path
        assertThat(DocumentFormat.fromMediaType(null)).isEmpty();
    }
}
