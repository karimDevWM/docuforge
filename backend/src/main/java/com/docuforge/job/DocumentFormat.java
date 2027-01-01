package com.docuforge.job;

import java.util.Optional;

/**
 * The document formats this service handles.
 *
 * <p>Deliberately not derived from a filename: format is decided from the leading bytes of the
 * upload (threat T5), and this enum is the vocabulary that decision produces.
 */
public enum DocumentFormat {
    DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
    PDF("application/pdf", "pdf");

    private final String mediaType;
    private final String extension;

    DocumentFormat(String mediaType, String extension) {
        this.mediaType = mediaType;
        this.extension = extension;
    }

    public String mediaType() {
        return mediaType;
    }

    public String extension() {
        return extension;
    }

    public static Optional<DocumentFormat> fromMediaType(String value) {
        if (value == null) {
            return Optional.empty();
        }
        for (DocumentFormat format : values()) {
            if (format.mediaType.equalsIgnoreCase(value)) {
                return Optional.of(format);
            }
        }
        return Optional.empty();
    }
}
