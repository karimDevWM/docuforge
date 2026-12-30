package com.docuforge.common;

/**
 * Base type for every failure this service reports to a client.
 *
 * <p>Carries an {@link ErrorCode} so the web layer can build a Problem Details response without
 * inspecting the exception class or, worse, parsing its message.
 *
 * <p><strong>The message must never contain user document content</strong> — no filename, no
 * extracted text, no excerpt. It is logged and returned over the wire (CLAUDE.md §4).
 */
public abstract class DocuForgeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient ErrorCode errorCode;

    protected DocuForgeException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    protected DocuForgeException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
