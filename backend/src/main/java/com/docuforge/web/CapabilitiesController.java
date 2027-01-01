package com.docuforge.web;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.docuforge.config.DocuForgeProperties;
import com.docuforge.config.UploadLimits;
import com.docuforge.job.SupportedConversions;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * The one place a client asks what the service accepts, so that it holds no business rules of its
 * own (CLAUDE.md §3 rule 5).
 *
 * <p>Known limitation: {@code ocrAvailable} reflects configuration only. It reports {@code true}
 * when OCR is enabled even if Tesseract is not installed; #20 replaces it with a real check.
 */
@RestController
@Tag(name = "Capabilities", description = "Limits and supported conversions")
public class CapabilitiesController {

    private final UploadLimits uploadLimits;
    private final DocuForgeProperties properties;

    public CapabilitiesController(UploadLimits uploadLimits, DocuForgeProperties properties) {
        this.uploadLimits = uploadLimits;
        this.properties = properties;
    }

    @GetMapping(path = "/api/v1/capabilities", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Read the supported conversions and the service limits")
    @ApiResponse(responseCode = "200", description = "The current capabilities")
    public CapabilitiesResponse capabilities() {
        return CapabilitiesResponse.of(
                SupportedConversions.all(),
                uploadLimits.maxUploadBytes(),
                properties.retention().ttl(),
                properties.ocr().enabled());
    }
}
