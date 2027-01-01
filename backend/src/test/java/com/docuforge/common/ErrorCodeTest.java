package com.docuforge.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

/**
 * The error catalogue is part of the API contract: clients branch on {@code type}.
 *
 * <p>These tests exist to make an accidental rename or a duplicated slug fail here rather than in
 * somebody's client six weeks later.
 */
class ErrorCodeTest {

    @Test
    void slugs_expectsAllDistinct() {
        var duplicates = Arrays.stream(ErrorCode.values())
                .collect(Collectors.groupingBy(ErrorCode::slug, Collectors.counting()))
                .entrySet()
                .stream()
                .filter(e -> e.getValue() > 1)
                .map(java.util.Map.Entry::getKey)
                .toList();

        assertThat(duplicates)
                .as("two codes sharing a slug would be ambiguous to a client")
                .isEmpty();
    }

    @Test
    void typeUris_expectsStableAbsoluteFormPerSlug() {
        for (ErrorCode code : ErrorCode.values()) {
            assertThat(code.type())
                    .as("type for %s", code.name())
                    .isEqualTo("https://docuforge.dev/problems/" + code.slug());
        }
    }

    @Test
    void slugs_expectsKebabCase() {
        for (ErrorCode code : ErrorCode.values()) {
            assertThat(code.slug()).as("slug for %s", code.name()).matches("^[a-z]+(-[a-z]+)*$");
        }
    }

    @Test
    void statuses_expectsClientOrServerError() {
        for (ErrorCode code : ErrorCode.values()) {
            assertThat(code.status().isError()).as("status for %s", code.name()).isTrue();
        }
    }
}
