package com.docuforge.web;

import java.net.URI;
import java.time.Instant;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.docuforge.common.DocuForgeException;
import com.docuforge.common.ErrorCode;

/**
 * Turns every exception that reaches the web layer into an RFC 9457 Problem Details response.
 *
 * <p>This is one of the deliberate boundaries where catching broadly is allowed (CLAUDE.md §5):
 * nothing may escape as a stack trace or a default error page. Two rules hold without exception:
 *
 * <ul>
 *   <li>the response body never contains a stack trace, a class name, or a SQL fragment;
 *   <li>the response body never contains user document content — not a filename, not an excerpt.
 * </ul>
 *
 * <p>Unexpected failures are logged with their cause and answered with a generic message, so an
 * operator can diagnose from the correlation id without the client learning anything exploitable.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(DocuForgeException.class)
    public ResponseEntity<ProblemDetail> handleDocuForge(DocuForgeException ex, HttpServletRequest request) {
        ErrorCode code = ex.errorCode();
        log.warn("request failed: code={} path={}", code.slug(), request.getRequestURI());
        return ResponseEntity.status(code.status()).body(problem(code, ex.getMessage(), request.getRequestURI()));
    }

    /**
     * Anything we did not anticipate. The client gets a generic message; the detail goes to the log.
     *
     * <p>Catching {@link Exception} here is the point of the class, not an oversight.
     */
    @SuppressWarnings("IllegalCatch")
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("unhandled exception at path={}", request.getRequestURI(), ex);
        return ResponseEntity.status(ErrorCode.INTERNAL.status())
                .body(problem(ErrorCode.INTERNAL, "An unexpected error occurred.", request.getRequestURI()));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail body = problem(ErrorCode.VALIDATION_FAILED, "One or more fields are invalid.", path(request));
        body.setProperty(
                "errors",
                ex.getBindingResult().getFieldErrors().stream()
                        .map(f -> java.util.Map.of(
                                "field", f.getField(), "message", String.valueOf(f.getDefaultMessage())))
                        .toList());
        return ResponseEntity.status(ErrorCode.VALIDATION_FAILED.status())
                .headers(headers)
                .body(body);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // The parser's message can echo the payload, so it is logged and not returned.
        log.warn("unreadable request body at path={}", path(request));
        ProblemDetail body =
                problem(ErrorCode.VALIDATION_FAILED, "The request body could not be parsed.", path(request));
        return ResponseEntity.status(ErrorCode.VALIDATION_FAILED.status())
                .headers(headers)
                .body(body);
    }

    /** Catches 404s and anything else Spring raises before a controller is reached. */
    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail detail) {
            ErrorCode code =
                    switch (statusCode.value()) {
                        case 404 -> ErrorCode.NOT_FOUND;
                        case 405 -> ErrorCode.METHOD_NOT_ALLOWED;
                        default -> ErrorCode.INTERNAL;
                    };
            detail.setType(URI.create(code.type()));
            detail.setTitle(code.title());
            detail.setProperty("code", code.slug());
            detail.setProperty("timestamp", Instant.now().toString());
            if (code == ErrorCode.NOT_FOUND) {
                // Spring's default detail is "No static resource <path>.", which tells a client
                // about the resolver chain and confirms how the path was interpreted. The path is
                // already echoed in `instance`; the mechanism behind it is not the client's business.
                detail.setDetail("The requested resource does not exist.");
            }
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    private static ProblemDetail problem(ErrorCode code, String detail, String path) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.status(), detail);
        problem.setType(URI.create(code.type()));
        problem.setTitle(code.title());
        problem.setInstance(URI.create(path));
        problem.setProperty("code", code.slug());
        problem.setProperty("timestamp", Instant.now().toString());
        return problem;
    }

    private static String path(WebRequest request) {
        return request.getDescription(false).replaceFirst("^uri=", "");
    }
}
