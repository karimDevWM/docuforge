package com.docuforge.common;

/** A job or result that does not exist, or is no longer available. */
public class ResourceNotFoundException extends DocuForgeException {

    private static final long serialVersionUID = 1L;

    public ResourceNotFoundException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
