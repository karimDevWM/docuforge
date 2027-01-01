package com.docuforge.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.web.servlet.MultipartProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.docuforge.config.DocuForgeProperties;
import com.docuforge.config.UploadLimits;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The HTTP contract of the capabilities endpoint, on an MVC-only context.
 *
 * <p>The context has no {@code DataSource}, JPA or Flyway, so its starting at all shows that the
 * endpoint's object graph needs no database. It does not show how the running application behaves
 * during a PostgreSQL outage.
 */
@WebMvcTest(controllers = CapabilitiesController.class)
@EnableConfigurationProperties({DocuForgeProperties.class, MultipartProperties.class})
@Import(UploadLimits.class)
class CapabilitiesWebSliceIT {

    private static final String PATH = "/api/v1/capabilities";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void capabilities_givenAnonymousGet_expectsExactlyTheDocumentedShape() throws Exception {
        // given no credentials
        // when the capabilities are requested
        String body = mockMvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andReturn()
                .getResponse()
                .getContentAsString();

        // then there are exactly four fields of the documented types
        JsonNode json = objectMapper.readTree(body);
        assertThat(json.fieldNames())
                .toIterable()
                .containsExactlyInAnyOrder("formatPairs", "maxUploadBytes", "retentionTtl", "ocrAvailable");
        assertThat(json.get("maxUploadBytes").isIntegralNumber()).isTrue();
        assertThat(json.get("retentionTtl").isTextual()).isTrue();
        assertThat(json.get("ocrAvailable").isBoolean()).isTrue();
        assertThat(json.get("formatPairs").isArray()).isTrue();
        assertThat(json.get("formatPairs"))
                .allSatisfy(pair ->
                        assertThat(pair.fieldNames()).toIterable().containsExactlyInAnyOrder("source", "target"));
    }

    @Test
    void capabilities_expectsBothCoreConversions() throws Exception {
        // given the shipped catalogue
        // when the capabilities are requested
        // then both directions are listed
        mockMvc.perform(get(PATH))
                .andExpect(jsonPath("$.formatPairs[?(@.source == 'DOCX' && @.target == 'PDF')]")
                        .isNotEmpty())
                .andExpect(jsonPath("$.formatPairs[?(@.source == 'PDF' && @.target == 'DOCX')]")
                        .isNotEmpty());
    }

    /**
     * Asserts that no CORS grant is issued today. It does not demonstrate a working allow-list,
     * because none is configured; it fails if someone adds a blanket grant.
     */
    @Test
    void capabilities_givenForeignOrigin_expectsNoCorsGrant() throws Exception {
        // given an origin that no allow-list names
        // when it requests the capabilities
        // then no CORS grant is issued
        mockMvc.perform(get(PATH).header(HttpHeaders.ORIGIN, "https://not-allowed.example"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
    }

    @Test
    void capabilities_givenPost_expectsMethodNotAllowedProblem() throws Exception {
        // given a route that only answers GET
        // when it is called with POST
        // then the problem names the method as the failure
        mockMvc.perform(post(PATH))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("method-not-allowed"));
    }

    @Test
    void capabilities_expectsNoInternalsDisclosed() throws Exception {
        // given an anonymous caller
        // when the capabilities are requested
        // then the body names no internal component or path
        String body = mockMvc.perform(get(PATH)).andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("jdbc", "soffice", "password", "/home", "/usr", "/tmp");
    }

    @Nested
    @TestPropertySource(
            properties = {
                "spring.servlet.multipart.max-file-size=10MB",
                "spring.servlet.multipart.max-request-size=10MB"
            })
    class WithTenMegabyteLimit {

        @Autowired
        private MockMvc nestedMockMvc;

        @Test
        void capabilities_givenTenMegabytes_expectsThatManyBytes() throws Exception {
            // given 10MB multipart limits
            // when the capabilities are requested
            // then that many bytes are published
            nestedMockMvc
                    .perform(get(PATH))
                    .andExpect(jsonPath("$.maxUploadBytes").value(10_485_760));
        }
    }

    @Nested
    @TestPropertySource(
            properties = {"spring.servlet.multipart.max-file-size=1GB", "spring.servlet.multipart.max-request-size=1GB"
            })
    class WithOneGigabyteLimit {

        @Autowired
        private MockMvc nestedMockMvc;

        @Test
        void capabilities_givenOneGigabyte_expectsThatManyBytes() throws Exception {
            // given 1GB multipart limits
            // when the capabilities are requested
            // then that many bytes are published
            nestedMockMvc
                    .perform(get(PATH))
                    .andExpect(jsonPath("$.maxUploadBytes").value(1_073_741_824));
        }
    }

    @Nested
    @TestPropertySource(properties = "docuforge.retention.ttl=PT2H")
    class WithTwoHourRetention {

        @Autowired
        private MockMvc nestedMockMvc;

        @Test
        void capabilities_givenTwoHourTtl_expectsIsoString() throws Exception {
            // given a two-hour retention
            // when the capabilities are requested
            // then it is published as an ISO-8601 string
            nestedMockMvc
                    .perform(get(PATH))
                    .andExpect(jsonPath("$.retentionTtl").value("PT2H"));
        }
    }

    @Nested
    @TestPropertySource(properties = "docuforge.ocr.enabled=true")
    class WithOcrEnabled {

        @Autowired
        private MockMvc nestedMockMvc;

        @Test
        void capabilities_givenOcrEnabled_expectsAvailable() throws Exception {
            // given OCR enabled by configuration
            // when the capabilities are requested
            // then it is published as available
            nestedMockMvc
                    .perform(get(PATH))
                    .andExpect(jsonPath("$.ocrAvailable").value(true));
        }
    }
}
