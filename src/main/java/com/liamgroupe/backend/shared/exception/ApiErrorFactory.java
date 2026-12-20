package com.liamgroupe.backend.shared.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
public class ApiErrorFactory {

    private static final Logger LOGGER = LoggerFactory.getLogger(ApiErrorFactory.class);

    public ApiError unauthorized(HttpServletRequest request) {
        return create(HttpStatus.UNAUTHORIZED, "AUTHENTICATION_REQUIRED", "Authentification requise.", request);
    }

    public ApiError forbidden(HttpServletRequest request) {
        return create(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Accès refusé.", request);
    }

    public ApiError create(HttpStatusCode status, String code, String message, HttpServletRequest request) {
        return create(status, code, message, request, List.of(), null);
    }

    ApiError create(HttpStatusCode status, String code, String message, HttpServletRequest request,
                    List<ApiError.FieldError> fields, Exception cause) {
        String path = request.getRequestURI();
        String traceId = MDC.get("traceId");
        if (status.is5xxServerError()) {
            LOGGER.error("HTTP {} {} path={} traceId={}", status.value(), code, path, traceId, cause);
        } else if (status.is4xxClientError()) {
            LOGGER.warn("HTTP {} {} path={} traceId={}", status.value(), code, path, traceId);
        }

        return new ApiError(Instant.now(), status.value(), code, message, path, fields);
    }
}
