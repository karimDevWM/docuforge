package com.docuforge.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.web.servlet.MultipartProperties;
import org.springframework.util.unit.DataSize;

import com.docuforge.config.DocuForgeProperties;
import com.docuforge.config.UploadLimits;
import com.docuforge.job.DocumentFormat;

class CapabilitiesControllerTest {

    @ParameterizedTest
    @CsvSource({"PT1H, false", "PT2H, true"})
    void capabilities_givenConfiguration_expectsItReported(String ttl, boolean ocr) {
        // given hand-built configuration
        MultipartProperties multipart = new MultipartProperties();
        multipart.setMaxFileSize(DataSize.ofMegabytes(10));
        multipart.setMaxRequestSize(DataSize.ofMegabytes(10));
        DocuForgeProperties properties = new DocuForgeProperties(
                new DocuForgeProperties.Retention(Duration.parse(ttl)), new DocuForgeProperties.Ocr(ocr));

        // when the capabilities are read
        CapabilitiesResponse response =
                new CapabilitiesController(new UploadLimits(multipart), properties).capabilities();

        // then all four values follow the configuration
        assertThat(response.formatPairs())
                .containsExactly(
                        new CapabilitiesResponse.ConversionPair(DocumentFormat.DOCX, DocumentFormat.PDF),
                        new CapabilitiesResponse.ConversionPair(DocumentFormat.PDF, DocumentFormat.DOCX));
        assertThat(response.maxUploadBytes()).isEqualTo(10_485_760L);
        assertThat(response.retentionTtl()).isEqualTo(ttl);
        assertThat(response.ocrAvailable()).isEqualTo(ocr);
    }
}
