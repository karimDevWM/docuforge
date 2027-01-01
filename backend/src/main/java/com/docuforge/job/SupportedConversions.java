package com.docuforge.job;

import java.util.List;

/**
 * The single declaration of the conversions the service is built to support.
 *
 * <p>A constant rather than configuration on purpose: an operator must not be able to advertise a
 * pair that no engine can perform. #7 replaces this with the engine registry.
 */
public final class SupportedConversions {

    private static final List<FormatPair> ALL = List.of(
            new FormatPair(DocumentFormat.DOCX, DocumentFormat.PDF),
            new FormatPair(DocumentFormat.PDF, DocumentFormat.DOCX));

    private SupportedConversions() {}

    public static List<FormatPair> all() {
        return ALL;
    }
}
