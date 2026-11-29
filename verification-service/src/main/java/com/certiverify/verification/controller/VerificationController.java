package com.certiverify.verification.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.certiverify.verification.dto.VerificationResponse;
import com.certiverify.verification.service.VerificationService;

@RestController
@RequestMapping("/api/verify")
public class VerificationController {

    private final VerificationService verificationService;

    public VerificationController(VerificationService verificationService) {
        this.verificationService = verificationService;
    }

    /** Public: anyone can verify a certificate by its ID. */
    @GetMapping("/{certificateId}")
    public ResponseEntity<VerificationResponse> verify(
            @PathVariable("certificateId")
            String certificateId) {

        return ResponseEntity.ok(verificationService.verify(certificateId));
    }
}
