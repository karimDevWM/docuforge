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

    /**
     * The configured multipart ceiling: the smaller of the file limit and the request limit.
     *
     * <p>It is not byte-exact. Multipart framing and any other form field also count against
     * {@code max-request-size}, so unless that limit leaves room for them above
     * {@code max-file-size}, a file of exactly this size is rejected. When either limit is
     * {@code -1}, Spring's "unlimited", this returns {@code -1}: the upload limit required by
     * CLAUDE.md §4 is then switched off, at least in part.
     */
    public long maxUploadBytes() {
        return Math.min(
                multipart.getMaxFileSize().toBytes(),
                multipart.getMaxRequestSize().toBytes());
    }
}
