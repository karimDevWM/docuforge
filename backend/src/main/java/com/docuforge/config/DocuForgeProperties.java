package com.docuforge.config;

import java.time.Duration;
import java.util.Objects;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The {@code docuforge.*} settings that code reads, bound once so a value has one typed home.
 *
 * <p>Every section has a default in {@code application.yml}. A missing one means that block was
 * deleted, and failing at startup is better than handing {@code null} to another package.
 */
@ConfigurationProperties(prefix = "docuforge")
public record DocuForgeProperties(Retention retention, Ocr ocr) {

    public DocuForgeProperties {
        Objects.requireNonNull(retention, "docuforge.retention is not configured");
        Objects.requireNonNull(ocr, "docuforge.ocr is not configured");
    }

    /** How long an uploaded document and its result survive. */
    public record Retention(Duration ttl) {

        public Retention {
            Objects.requireNonNull(ttl, "docuforge.retention.ttl is not configured");
        }
    }

    /** Whether OCR is offered. This is the configured intent, not a check that Tesseract runs. */
    public record Ocr(boolean enabled) {}
}
