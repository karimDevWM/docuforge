package com.docuforge.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** The spec refuses nonsense at construction, so no job can be created in an impossible shape. */
class ConversionJobSpecTest {

    @Test
    void spec_givenSameSourceAndTarget_expectsRejected() {
        assertThatThrownBy(() -> new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.PDF, 1L, "store/x", false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must differ");
    }

    @Test
    void spec_givenNegativeSize_expectsRejected() {
        assertThatThrownBy(() -> new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, -1L, "store/x", false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void spec_givenNulls_expectsRejected() {
        assertThatThrownBy(() -> new ConversionJobSpec(null, DocumentFormat.DOCX, 1L, "store/x", false))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, 1L, null, false))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void spec_givenValidInput_expectsAccepted() {
        ConversionJobSpec spec =
                new ConversionJobSpec(DocumentFormat.PDF, DocumentFormat.DOCX, 2048L, "store/ok", true);

        assertThat(spec.sourceFormat()).isEqualTo(DocumentFormat.PDF);
        assertThat(spec.targetFormat()).isEqualTo(DocumentFormat.DOCX);
        assertThat(spec.sourceBytes()).isEqualTo(2048L);
        assertThat(spec.ocrRequested()).isTrue();
    }
}
