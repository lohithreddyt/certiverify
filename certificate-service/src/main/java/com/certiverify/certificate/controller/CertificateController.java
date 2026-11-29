package com.certiverify.certificate.controller;

import java.net.URI;
import java.util.List;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.certiverify.certificate.dto.CertificateUpdateRequest;
import com.certiverify.certificate.dto.PublicKeyResponse;
import com.certiverify.certificate.entity.Certificate;
import com.certiverify.certificate.service.CertificateService;
import com.certiverify.certificate.service.DigitalSignatureService;
import com.certiverify.certificate.service.QrCodeService;

@RestController
@RequestMapping("/api/certificates")
public class CertificateController {

    private final CertificateService service;
    private final DigitalSignatureService signatureService;
    private final QrCodeService qrCodeService;

    public CertificateController(
            CertificateService service,
            DigitalSignatureService signatureService,
            QrCodeService qrCodeService) {

        this.service = service;
        this.signatureService = signatureService;
        this.qrCodeService = qrCodeService;
    }

    /** 201 Created + Location header. */
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping
    public ResponseEntity<Certificate> generate(
            @RequestParam("holderName")
            String holderName,

            @RequestParam("institutionName")
            String institutionName,

            @RequestParam("courseName")
            String courseName) {

        requireText("holderName", holderName);
        requireText("institutionName", institutionName);
        requireText("courseName", courseName);

        Certificate certificate =
                service.generate(
                    holderName,
                    institutionName,
                    courseName
                );

        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .replaceQuery(null)
                .path("/{certificateId}")
                .buildAndExpand(certificate.getCertificateId())
                .toUri();

        return ResponseEntity.created(location).body(certificate);
    }

    /**
     * Public: the key that verifies certificate signatures.
     * (A literal path, so it wins over /{certificateId}.)
     */
    @GetMapping("/public-key")
    public ResponseEntity<PublicKeyResponse> getPublicKey() {

        return ResponseEntity.ok(new PublicKeyResponse(
                signatureService.getKeyId(),
                DigitalSignatureService.ALGORITHM,
                signatureService.getPublicKeyBase64()));
    }

    /**
     * Public: PNG QR code that opens the verification URL of this
     * certificate. Print it on the certificate so anyone can scan and verify.
     */
    @GetMapping("/{certificateId}/qr")
    public ResponseEntity<byte[]> getQrCode(
            @PathVariable("certificateId")
            String certificateId,

            @RequestParam(name = "size", defaultValue = "300")
            int size) {

        // 404 when the certificate does not exist
        service.findByCertificateId(certificateId);

        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noStore())
                .body(qrCodeService.generatePng(certificateId, size));
    }

    /** Public: used for verification. */
    @GetMapping("/{certificateId}")
    public ResponseEntity<Certificate> getCertificate(
            @PathVariable("certificateId")
            String certificateId) {

        Certificate certificate =
                service.findByCertificateId(
                    certificateId);

        return ResponseEntity.ok(certificate);
    }

    /** Authenticated list. Optional filters: ?status=VALID&institutionName=abc */
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping
    public ResponseEntity<List<Certificate>> getAll(
            @RequestParam(name = "status", required = false)
            String status,

            @RequestParam(name = "institutionName", required = false)
            String institutionName) {

        return ResponseEntity.ok(
                service.search(status, institutionName));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PutMapping("/{certificateId}")
    public ResponseEntity<Certificate> update(
            @PathVariable("certificateId")
            String certificateId,

            @Valid
            @RequestBody
            CertificateUpdateRequest request) {

        return ResponseEntity.ok(
                service.update(certificateId, request));
    }

    /** ADMIN only (enforced in SecurityConfig). */
    @SecurityRequirement(name = "bearerAuth")
    @DeleteMapping("/{certificateId}")
    public ResponseEntity<Void> delete(
            @PathVariable("certificateId")
            String certificateId) {

        service.delete(certificateId);

        return ResponseEntity.noContent().build();
    }

    private void requireText(String field, String value) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    field + " must not be blank");
        }
    }
}
