package com.docuforge.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import com.docuforge.support.PostgresIntegrationTest;

/**
 * The skeleton's observable contract: it starts, it reports readiness, and it publishes an OpenAPI
 * 3.1 document.
 *
 * <p>The OpenAPI assertions matter beyond this ticket: the Angular client is generated from this
 * document (ADR-0003), so if it stops being served or drops to 3.0 the frontend build breaks in a
 * way that is tedious to trace back here.
 */
@AutoConfigureMockMvc
class ApiContractTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void readinessProbe_expectsUp() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void livenessProbe_expectsUp() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void healthEndpoint_expectsNoDetailsDisclosed() throws Exception {
        // given show-details: never — health is public, so it must not describe internals
        String body = mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(body).doesNotContain("components").doesNotContain("diskSpace");
    }

    @Test
    void openApiDocument_expectsServedAsVersion31WithTitle() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").value(org.hamcrest.Matchers.startsWith("3.1")))
                .andExpect(jsonPath("$.info.title").value("DocuForge API"))
                .andExpect(jsonPath("$.info.version").value("0.1.0"));
    }
}
