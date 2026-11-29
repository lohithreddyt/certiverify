package com.certiverify.verification.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.certiverify.verification.dto.CertificateResponse;
import com.certiverify.verification.dto.PublicKeyResponse;

@FeignClient(name = "CERTIFICATE-SERVICE")
public interface CertificateServiceClient {

    @GetMapping("/api/certificates/{certificateId}")
    CertificateResponse getCertificate(
            @PathVariable("certificateId")
            String certificateId);

    /** Public key that certificate signatures are checked against. */
    @GetMapping("/api/certificates/public-key")
    PublicKeyResponse getPublicKey();
}