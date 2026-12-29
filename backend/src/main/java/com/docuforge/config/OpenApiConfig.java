package com.docuforge.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;

/**
 * Describes the public API.
 *
 * <p>This document is the contract the Angular client is generated from (ADR-0003). It is not
 * documentation that trails the code — a drift between the two is a build failure, so treat the
 * annotations on controllers as part of the implementation rather than as commentary.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI docuForgeOpenApi(@Value("${docuforge.api.version:0.1.0}") String version) {
        return new OpenAPI()
                .info(new Info()
                        .title("DocuForge API")
                        .version(version)
                        .description(
                                """
                                Converts Word documents to PDF, and PDF documents to editable Word.

                                Conversion is asynchronous: submitting a document creates a job and returns
                                immediately. Clients follow the job by polling its status or subscribing to
                                its event stream.

                                Errors use RFC 9457 Problem Details (`application/problem+json`).
                                """)
                        .license(new License().name("Proprietary")))
                .servers(List.of(new Server().url("/").description("This server")));
    }
}
