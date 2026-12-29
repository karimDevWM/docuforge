package com.docuforge.common;

/**
 * The uploaded document was refused before or during conversion.
 *
 * <p>Thrown for a document that fails validation — wrong type, too large, encrypted, structurally
 * hostile. The reason given to the client describes the rule that was broken, never the content
 * that broke it.
 */
public class DocumentRejectedException extends DocuForgeException {

    private static final long serialVersionUID = 1L;

    public DocumentRejectedException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }

    public DocumentRejectedException(ErrorCode errorCode, String message, Throwable cause) {
        super(errorCode, message, cause);
    }
}
