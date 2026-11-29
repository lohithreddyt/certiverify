package com.certiverify.certificate.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Returns the same JSON error body as the rest of the API for
 * 401 (missing / invalid / expired token) and 403 (role not allowed),
 * instead of an empty response.
 */
public class RestSecurityErrorHandler
        implements AuthenticationEntryPoint, AccessDeniedHandler {

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception) throws IOException {

        String detail = exception.getMessage() == null ? "" : exception.getMessage();

        String message;
        String challenge;

        if (detail.toLowerCase().contains("expired")) {
            message = "Token has expired. Please log in again.";
            challenge = "Bearer error=\"invalid_token\", error_description=\"token expired\"";
        } else if (request.getHeader("Authorization") == null) {
            message = "Authentication is required. Send a Bearer token.";
            challenge = "Bearer";
        } else {
            message = "Token is invalid.";
            challenge = "Bearer error=\"invalid_token\"";
        }

        response.setHeader("WWW-Authenticate", challenge);
        write(response, request, HttpStatus.UNAUTHORIZED, message);
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException exception) throws IOException {

        write(response, request, HttpStatus.FORBIDDEN,
                "You do not have permission to perform this action.");
    }

    private void write(
            HttpServletResponse response,
            HttpServletRequest request,
            HttpStatus status,
            String message) throws IOException {

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        response.getWriter().write(
                "{\"timestamp\":\"" + Instant.now() + "\","
              + "\"status\":" + status.value() + ","
              + "\"error\":\"" + status.getReasonPhrase() + "\","
              + "\"message\":\"" + message + "\","
              + "\"path\":\"" + escape(request.getRequestURI()) + "\"}");
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
