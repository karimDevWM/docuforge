package com.docuforge.web;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import com.docuforge.support.PostgresIntegrationTest;

/** The endpoint in the whole application, with its shipped defaults. */
@AutoConfigureMockMvc
class CapabilitiesIT extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void capabilities_givenDefaultConfiguration_expectsDocumentedValues() throws Exception {
        // given the configuration that ships
        // when the capabilities are requested
        // then the documented defaults are published
        mockMvc.perform(get("/api/v1/capabilities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxUploadBytes").value(52_428_800))
                .andExpect(jsonPath("$.retentionTtl").value("PT1H"))
                .andExpect(jsonPath("$.ocrAvailable").value(false));
    }

    @Test
    void openApiDocument_expectsCapabilitiesOperationAndSchema() throws Exception {
        // given the TypeScript client is generated from this document
        // when it is requested
        // then the operation and its schema are both in it
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/capabilities'].get.responses['200']")
                        .exists())
                .andExpect(jsonPath("$.components.schemas.CapabilitiesResponse.properties.maxUploadBytes.format")
                        .value("int64"))
                .andExpect(jsonPath("$.components.schemas.ConversionPair.properties.source.enum")
                        .isArray())
                // an optional property would force the client to hardcode a fallback limit
                .andExpect(jsonPath("$.components.schemas.CapabilitiesResponse.required")
                        .value(containsInAnyOrder("formatPairs", "maxUploadBytes", "retentionTtl", "ocrAvailable")))
                .andExpect(jsonPath("$.components.schemas.ConversionPair.required")
                        .value(containsInAnyOrder("source", "target")));
    }
}
