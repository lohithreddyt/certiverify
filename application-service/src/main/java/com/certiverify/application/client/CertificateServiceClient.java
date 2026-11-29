package com.certiverify.application.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import com.certiverify.application.dto.CertificateResponse;
import com.certiverify.application.dto.CertificateUpdateRequest;

@FeignClient(name = "CERTIFICATE-SERVICE")
public interface CertificateServiceClient {

    @PostMapping("/api/certificates")
    CertificateResponse generateCertificate(
            @RequestParam("holderName")
            String holderName,

            @RequestParam("institutionName")
            String institutionName,

            @RequestParam("courseName")
            String courseName
    );

    @PutMapping("/api/certificates/{certificateId}")
    CertificateResponse updateCertificate(
            @PathVariable("certificateId")
            String certificateId,

            @RequestBody
            CertificateUpdateRequest request
    );
}
