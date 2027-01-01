package com.docuforge.job;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class FormatPairTest {

    @Test
    void constructor_givenSameSourceAndTarget_expectsIllegalArgument() {
        // given one format
        // when it is paired with itself
        // then the pair is refused
        assertThatThrownBy(() -> new FormatPair(DocumentFormat.PDF, DocumentFormat.PDF))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_givenNullSource_expectsNullPointer() {
        assertThatThrownBy(() -> new FormatPair(null, DocumentFormat.PDF)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void constructor_givenNullTarget_expectsNullPointer() {
        assertThatThrownBy(() -> new FormatPair(DocumentFormat.PDF, null)).isInstanceOf(NullPointerException.class);
    }
}
