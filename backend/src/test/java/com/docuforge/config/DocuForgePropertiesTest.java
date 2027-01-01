package com.docuforge.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class DocuForgePropertiesTest {

    @Test
    void constructor_givenMissingRetention_expectsNullPointer() {
        // given no retention section
        DocuForgeProperties.Ocr ocr = new DocuForgeProperties.Ocr(false);

        // when the properties are built
        // then the missing section is named
        assertThatThrownBy(() -> new DocuForgeProperties(null, ocr))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("docuforge.retention");
    }

    @Test
    void constructor_givenMissingOcr_expectsNullPointer() {
        // given no OCR section
        DocuForgeProperties.Retention retention = new DocuForgeProperties.Retention(Duration.ofHours(1));

        // when the properties are built
        // then the missing section is named
        assertThatThrownBy(() -> new DocuForgeProperties(retention, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("docuforge.ocr");
    }

    @Test
    void constructor_givenMissingTtl_expectsNullPointer() {
        // given no time to live
        // when the retention section is built
        // then the missing property is named
        assertThatThrownBy(() -> new DocuForgeProperties.Retention(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("docuforge.retention.ttl");
    }
}
