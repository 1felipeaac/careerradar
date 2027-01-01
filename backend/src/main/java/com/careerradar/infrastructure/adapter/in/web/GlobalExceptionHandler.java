package com.careerradar.infrastructure.adapter.in.web;

import com.careerradar.domain.exception.DomainException;
import com.careerradar.domain.exception.DuplicateJobPostingException;
import com.careerradar.domain.exception.EntityNotFoundException;
import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.exception.InvalidStateTransitionException;
import com.careerradar.domain.exception.UnauthorizedAccessException;
import com.careerradar.infrastructure.adapter.out.ai.AiNonRetryableException;
import com.careerradar.infrastructure.adapter.out.ai.AiTransientException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.net.URI;
import java.time.Instant;
import java.util.List;

/**
 * Global exception mapper returning RFC 7807 ProblemDetail payloads.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(DomainException.class)
    public ProblemDetail handleDomainException(DomainException ex) {
        HttpStatus status = switch (ex) {
            case InvalidDomainValueException ignored -> HttpStatus.BAD_REQUEST;
            case EntityNotFoundException ignored -> HttpStatus.NOT_FOUND;
            case DuplicateJobPostingException ignored -> HttpStatus.CONFLICT;
            case InvalidStateTransitionException ignored -> HttpStatus.CONFLICT;
            case UnauthorizedAccessException ignored -> HttpStatus.FORBIDDEN;
        };

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, ex.getMessage());
        problem.setType(URI.create("https://careerradar.dev/errors/" + ex.getErrorCode().toLowerCase()));
        problem.setTitle(status.getReasonPhrase());
        problem.setProperty("errorCode", ex.getErrorCode());
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidationException(MethodArgumentNotValidException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Request validation failed"
        );
        problem.setType(URI.create("https://careerradar.dev/errors/validation_error"));
        problem.setTitle(HttpStatus.BAD_REQUEST.getReasonPhrase());
        problem.setProperty("errorCode", "VALIDATION_ERROR");
        List<String> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .toList();
        problem.setProperty("errors", errors);
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Request constraint validation failed"
        );
        problem.setType(URI.create("https://careerradar.dev/errors/validation_error"));
        problem.setTitle(HttpStatus.BAD_REQUEST.getReasonPhrase());
        problem.setProperty("errorCode", "VALIDATION_ERROR");
        List<String> errors = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .toList();
        problem.setProperty("errors", errors);
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String detail = "Invalid value '%s' for parameter '%s'".formatted(ex.getValue(), ex.getName());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        problem.setType(URI.create("https://careerradar.dev/errors/invalid_parameter"));
        problem.setTitle(HttpStatus.BAD_REQUEST.getReasonPhrase());
        problem.setProperty("errorCode", "INVALID_PARAMETER");
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadableMessage(HttpMessageNotReadableException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Malformed JSON request body or invalid enum/field value"
        );
        problem.setType(URI.create("https://careerradar.dev/errors/malformed_request"));
        problem.setTitle(HttpStatus.BAD_REQUEST.getReasonPhrase());
        problem.setProperty("errorCode", "MALFORMED_REQUEST");
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    @ExceptionHandler({MissingServletRequestPartException.class, MissingServletRequestParameterException.class})
    public ProblemDetail handleMissingPartOrParameter(Exception ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setType(URI.create("https://careerradar.dev/errors/missing_parameter"));
        problem.setTitle(HttpStatus.BAD_REQUEST.getReasonPhrase());
        problem.setProperty("errorCode", "MISSING_PARAMETER");
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleMaxUploadSizeExceeded(MaxUploadSizeExceededException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "Uploaded file exceeds maximum allowed size of 5MB"
        );
        problem.setType(URI.create("https://careerradar.dev/errors/payload_too_large"));
        problem.setTitle(HttpStatus.PAYLOAD_TOO_LARGE.getReasonPhrase());
        problem.setProperty("errorCode", "PAYLOAD_TOO_LARGE");
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN,
                "Authenticated user does not have sufficient privileges to access this resource"
        );
        problem.setType(URI.create("https://careerradar.dev/errors/forbidden"));
        problem.setTitle(HttpStatus.FORBIDDEN.getReasonPhrase());
        problem.setProperty("errorCode", "FORBIDDEN");
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    @ExceptionHandler({AiTransientException.class, CallNotPermittedException.class, RequestNotPermitted.class})
    public ProblemDetail handleAiTemporarilyUnavailable(RuntimeException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                "AI evaluation service is temporarily unavailable. Please retry shortly."
        );
        problem.setType(URI.create("https://careerradar.dev/errors/ai_service_unavailable"));
        problem.setTitle(HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase());
        problem.setProperty("errorCode", "AI_SERVICE_UNAVAILABLE");
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    @ExceptionHandler(AiNonRetryableException.class)
    public ProblemDetail handleAiProviderError(AiNonRetryableException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_GATEWAY,
                ex.getMessage()
        );
        problem.setType(URI.create("https://careerradar.dev/errors/ai_provider_error"));
        problem.setTitle(HttpStatus.BAD_GATEWAY.getReasonPhrase());
        problem.setProperty("errorCode", "AI_PROVIDER_ERROR");
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
