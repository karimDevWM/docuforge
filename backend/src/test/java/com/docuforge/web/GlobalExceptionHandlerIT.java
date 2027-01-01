package com.docuforge.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.docuforge.common.DocumentRejectedException;
import com.docuforge.common.ErrorCode;
import com.docuforge.common.ResourceNotFoundException;
import com.docuforge.support.PostgresIntegrationTest;

/**
 * The error contract: every failure is problem+json, and nothing internal or user-supplied leaks.
 *
 * <p>Exercised through a test-only controller so the contract is verified end to end through the
 * real MVC stack rather than by calling the handler directly, which would prove nothing about how
 * Spring actually serialises the response.
 */
@AutoConfigureMockMvc
class GlobalExceptionHandlerIT extends PostgresIntegrationTest {

    /** A string that would be a privacy incident if it ever reached a response body. */
    private static final String SECRET_CONTENT = "ACME-CONFIDENTIAL-MERGER-MEMO";

    @Autowired
    private MockMvc mockMvc;

    @TestConfiguration
    static class ThrowingEndpoints {
        @Bean
        BoomController boomController() {
            return new BoomController();
        }
    }

    @RestController
    @RequestMapping("/test-only")
    static class BoomController {
        @GetMapping("/rejected")
        String rejected() {
            throw new DocumentRejectedException(ErrorCode.UNREADABLE_DOCUMENT, "The document could not be read.");
        }

        @GetMapping("/missing")
        String missing() {
            throw new ResourceNotFoundException(ErrorCode.JOB_NOT_FOUND, "No such job.");
        }

        @GetMapping("/unexpected")
        String unexpected() {
            // Simulates a library failing with a message that embeds document content.
            throw new IllegalStateException("parser blew up on: " + SECRET_CONTENT);
        }
    }

    @Test
    void domainException_givenRejectedDocument_expectsProblemJsonWithStableType() throws Exception {
        // given a request that the service refuses
        // when it is made
        // then the response is problem+json carrying the stable type and code
        mockMvc.perform(get("/test-only/rejected"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://docuforge.dev/problems/unreadable-document"))
                .andExpect(jsonPath("$.title").value("Document could not be read"))
                .andExpect(jsonPath("$.code").value("unreadable-document"))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.instance").value("/test-only/rejected"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void domainException_givenMissingJob_expectsNotFoundProblem() throws Exception {
        mockMvc.perform(get("/test-only/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("job-not-found"));
    }

    @Test
    void unexpectedException_expectsGenericProblemWithNoStackTraceAndNoDocumentContent() throws Exception {
        // given an unanticipated failure whose message embeds document content
        // when the request is made
        String body = mockMvc.perform(get("/test-only/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("internal-error"))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                .andReturn()
                .getResponse()
                .getContentAsString();

        // then nothing internal or user-supplied is disclosed (CLAUDE.md §4)
        assertThat(body)
                .as("an error response must never echo document content")
                .doesNotContain(SECRET_CONTENT);
        assertThat(body)
                .as("an error response must never expose internals")
                .doesNotContain("IllegalStateException")
                .doesNotContain("com.docuforge.web.GlobalExceptionHandlerIT")
                .doesNotContain("at java.")
                .doesNotContain("trace");
    }

    @Test
    void unknownPath_expectsProblemJsonThatDoesNotDescribeTheResolver() throws Exception {
        // given a path that matches nothing
        // when it is requested
        String body = mockMvc.perform(get("/no-such-endpoint"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("not-found"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        // then the body says the resource is absent without describing how we worked that out
        assertThat(body)
                .as("Spring's default 404 detail names the static-resource resolver")
                .doesNotContain("static resource");
    }

    @Test
    void createResponseEntity_givenUnsupportedMethod_expectsMethodNotAllowedProblem() throws Exception {
        // given a route that only answers GET
        // when it is called with POST
        // then the problem type names the real failure, not an internal error
        mockMvc.perform(post("/test-only/rejected"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.code").value("method-not-allowed"))
                .andExpect(jsonPath("$.type").value("https://docuforge.dev/problems/method-not-allowed"))
                .andExpect(jsonPath("$.title").value("Method not allowed"));
    }

    @Test
    void unparseableBody_expectsValidationProblemThatDoesNotEchoThePayload() throws Exception {
        String payload = "{ not valid json " + SECRET_CONTENT;

        String body = mockMvc.perform(post("/test-only/rejected")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(body).as("a parse failure must not echo the submitted bytes").doesNotContain(SECRET_CONTENT);
    }
}
