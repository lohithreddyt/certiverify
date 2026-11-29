package com.certiverify.verification.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.certiverify.verification.dto.ErrorResponse;

import feign.FeignException;
import feign.RetryableException;

/**
 * Each kind of failure gets its own status code instead of reporting
 * everything as "404 not found".
 */
@RestControllerAdvice
public class VerificationExceptionHandler {

    // Certificate Service answered "404" -> the certificate really does not exist
    @ExceptionHandler(FeignException.NotFound.class)
    public ResponseEntity<ErrorResponse> handleNotFound(FeignException.NotFound e) {

        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse("Certificate is invalid or not found"));
    }

    // Certificate Service is down / timed out (no HTTP response at all)
    @ExceptionHandler(RetryableException.class)
    public ResponseEntity<ErrorResponse> handleUnavailable(RetryableException e) {

        return unavailable();
    }

    // Certificate Service answered with some other error
    @ExceptionHandler(FeignException.class)
    public ResponseEntity<ErrorResponse> handleDownstream(FeignException e) {

        // 503 also covers "no instance registered in Eureka" (load balancer)
        if (e.status() == 503 || e.status() == -1) {
            return unavailable();
        }

        return ResponseEntity
                .status(HttpStatus.BAD_GATEWAY)
                .body(new ErrorResponse(
                    "Certificate service returned an error (HTTP " + e.status() + ")"));
    }

    private ResponseEntity<ErrorResponse> unavailable() {

        return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ErrorResponse(
                    "Certificate service is unavailable. Please try again later."));
    }
}
