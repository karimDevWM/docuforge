package com.docuforge.config;

import org.springframework.boot.autoconfigure.web.servlet.MultipartProperties;
import org.springframework.stereotype.Component;

/**
 * The upload ceiling, read from the settings the servlet container actually enforces.
 *
 * <p>There is deliberately no {@code docuforge.*} property for this limit: a second number could
 * drift from the enforced one. With {@code spring.servlet.multipart.enabled=false} the
 * {@link MultipartProperties} bean is absent and startup fails, which is acceptable because the
 * service cannot work without multipart.
 */
@Component
public class UploadLimits {

    private final MultipartProperties multipart;

    public UploadLimits(MultipartProperties multipart) {
        this.multipart = multipart;
    }

    /** The largest single file accepted: an upload must fit both the file and the request limit. */
    public long maxUploadBytes() {
        return Math.min(
                multipart.getMaxFileSize().toBytes(),
                multipart.getMaxRequestSize().toBytes());
    }
}
