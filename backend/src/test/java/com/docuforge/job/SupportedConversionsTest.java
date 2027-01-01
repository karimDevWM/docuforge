package com.docuforge.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SupportedConversionsTest {

    @Test
    void all_expectsExactlyBothCoreConversions() {
        // given the declared catalogue
        // when it is read
        // then it holds the two directions the product promises, and no others
        assertThat(SupportedConversions.all())
                .containsExactly(
                        new FormatPair(DocumentFormat.DOCX, DocumentFormat.PDF),
                        new FormatPair(DocumentFormat.PDF, DocumentFormat.DOCX));
    }

    @Test
    void all_givenMutationAttempt_expectsRefused() {
        // given the published catalogue
        // when a caller tries to change it
        // then the change is refused
        assertThatThrownBy(() -> SupportedConversions.all().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
}
