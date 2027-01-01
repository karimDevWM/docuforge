package com.docuforge.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.web.servlet.MultipartProperties;
import org.springframework.util.unit.DataSize;

class UploadLimitsTest {

    @ParameterizedTest
    @CsvSource({
        "50MB, 50MB, 52428800",
        "10MB, 10MB, 10485760",
        "1GB, 1GB, 1073741824",
        "4GB, 4GB, 4294967296",
        "50MB, 10MB, 10485760",
        "10MB, 50MB, 10485760"
    })
    void maxUploadBytes_givenFileAndRequestLimits_expectsSmallerInBytes(String file, String request, long expected) {
        // given the two multipart limits
        MultipartProperties multipart = new MultipartProperties();
        multipart.setMaxFileSize(DataSize.parse(file));
        multipart.setMaxRequestSize(DataSize.parse(request));

        // when the ceiling is read
        long actual = new UploadLimits(multipart).maxUploadBytes();

        // then it is the smaller of the two
        assertThat(actual).isEqualTo(expected);
    }
}
