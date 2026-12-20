package com.liamgroupe.backend.shared.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.List;

@ControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private final ApiErrorFactory errors;

    public GlobalExceptionHandler(ApiErrorFactory errors) {
        this.errors = errors;
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    ResponseEntity<ApiError> notFound(ResourceNotFoundException error, HttpServletRequest request) {
        return businessError(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", error, request);
    }

    @ExceptionHandler(BusinessRuleException.class)
    ResponseEntity<ApiError> businessRule(BusinessRuleException error, HttpServletRequest request) {
        return businessError(HttpStatus.UNPROCESSABLE_ENTITY, "BUSINESS_RULE_VIOLATION", error, request);
    }

    @ExceptionHandler(ValidationException.class)
    ResponseEntity<ApiError> validation(ValidationException error, HttpServletRequest request) {
        return businessError(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", error, request);
    }

    @ExceptionHandler(ConflictException.class)
    ResponseEntity<ApiError> conflict(ConflictException error, HttpServletRequest request) {
        return businessError(HttpStatus.CONFLICT, "CONFLICT", error, request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> forbidden(AccessDeniedException error, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(errors.create(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Accès refusé.", request));
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ApiError> unauthorized(AuthenticationException error, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .body(errors.create(HttpStatus.UNAUTHORIZED, "AUTHENTICATION_REQUIRED", "Authentification requise.", request));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception error, HttpServletRequest request) {
        HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
        return ResponseEntity.status(status).body(errors.create(status, "INTERNAL_SERVER_ERROR",
                "Une erreur interne est survenue.", request, List.of(), error));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException error,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ApiError.FieldError> fields = error.getBindingResult().getFieldErrors().stream()
                .map(field -> new ApiError.FieldError(field.getField(), field.getDefaultMessage()))
                .toList();
        ApiError body = errors.create(status, "VALIDATION_ERROR", "La requête contient des champs invalides.",
                servletRequest(request), fields, null);
        return super.handleExceptionInternal(error, body, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception error, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        HttpStatus knownStatus = HttpStatus.resolve(status.value());
        String code = knownStatus == null ? "HTTP_ERROR" : knownStatus.name();
        String message = status.is5xxServerError() ? "Une erreur interne est survenue."
                : knownStatus == null ? "La requête a échoué." : knownStatus.getReasonPhrase();
        ApiError apiError = errors.create(status, code, message, servletRequest(request), List.of(), error);
        return super.handleExceptionInternal(error, apiError, headers, status, request);
    }

    private ResponseEntity<ApiError> businessError(HttpStatus status, String code, RuntimeException error,
            HttpServletRequest request) {
        return ResponseEntity.status(status).body(errors.create(status, code, error.getMessage(), request));
    }

    private static HttpServletRequest servletRequest(WebRequest request) {
        return ((ServletWebRequest) request).getRequest();
    }
}
