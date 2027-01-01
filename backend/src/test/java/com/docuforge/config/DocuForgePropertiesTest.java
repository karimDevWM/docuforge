package com.docuforge.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class DocuForgePropertiesTest {

    @Test
    void constructor_givenMissingRetention_expectsNullPointer() {
        assertThatThrownBy(() -> new DocuForgeProperties(null, new DocuForgeProperties.Ocr(false)))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("docuforge.retention");
    }

    @Test
    void constructor_givenMissingOcr_expectsNullPointer() {
        DocuForgeProperties.Retention retention = new DocuForgeProperties.Retention(Duration.ofHours(1));

        assertThatThrownBy(() -> new DocuForgeProperties(retention, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("docuforge.ocr");
    }

    @Test
    void constructor_givenMissingTtl_expectsNullPointer() {
        assertThatThrownBy(() -> new DocuForgeProperties.Retention(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("docuforge.retention.ttl");
    }
}
