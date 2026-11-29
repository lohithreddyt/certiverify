package com.certiverify.certificate.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.certiverify.certificate.dto.CertificateUpdateRequest;
import com.certiverify.certificate.entity.Certificate;
import com.certiverify.certificate.exception.ResourceNotFoundException;
import com.certiverify.certificate.repository.CertificateRepository;

@Service
public class CertificateService {

    private final CertificateRepository repository;
    private final DigitalSignatureService signatureService;

    public CertificateService(
            CertificateRepository repository,
            DigitalSignatureService signatureService) {

        this.repository = repository;
        this.signatureService = signatureService;
    }

    @Transactional
    public Certificate generate(
            String holderName,
            String institutionName,
            String courseName) {

        Certificate certificate =
                new Certificate();

        String certificateId = newUniqueCertificateId();

        String issueDate =
                LocalDate.now().toString();

        certificate.setCertificateId(
                certificateId);

        certificate.setHolderName(
                holderName.trim());

        certificate.setInstitutionName(
                institutionName.trim());

        certificate.setCourseName(
                courseName.trim());

        certificate.setIssueDate(
                issueDate);

        /*
         * The exact same data and order must be used
         * later by Verification Service.
         */
        String data =
                holderName.trim()
                + institutionName.trim()
                + courseName.trim()
                + issueDate;

        certificate.setCertificateHash(
                generateHash(data));

        certificate.setStatus("VALID");

        sign(certificate);

        return repository.save(certificate);
    }

    @Transactional(readOnly = true)
    public Certificate findByCertificateId(
            String certificateId) {

        return repository
                .findByCertificateId(certificateId)
                .orElseThrow(
                    () -> new ResourceNotFoundException(
                        "Certificate not found: " + certificateId
                    )
                );
    }

    @Transactional(readOnly = true)
    public List<Certificate> search(
            String status,
            String institutionName) {

        boolean hasStatus = status != null && !status.isBlank();
        boolean hasInstitution = institutionName != null && !institutionName.isBlank();

        if (hasStatus && hasInstitution) {
            return repository
                    .findByStatusIgnoreCaseAndInstitutionNameContainingIgnoreCase(
                        status.trim(), institutionName.trim());
        }

        if (hasStatus) {
            return repository.findByStatusIgnoreCase(status.trim());
        }

        if (hasInstitution) {
            return repository.findByInstitutionNameContainingIgnoreCase(
                    institutionName.trim());
        }

        return repository.findAll();
    }

    /**
     * Partial update. Because the hash is calculated from the holder,
     * institution, course and issue date, it is recalculated whenever
     * one of those changes, so verification keeps working.
     * The issue date and certificate ID never change.
     */
    @Transactional
    public Certificate update(
            String certificateId,
            CertificateUpdateRequest request) {

        Certificate certificate = findByCertificateId(certificateId);

        if (request.getHolderName() != null) {
            certificate.setHolderName(request.getHolderName().trim());
        }

        if (request.getInstitutionName() != null) {
            certificate.setInstitutionName(request.getInstitutionName().trim());
        }

        if (request.getCourseName() != null) {
            certificate.setCourseName(request.getCourseName().trim());
        }

        if (request.getStatus() != null) {
            certificate.setStatus(request.getStatus().trim().toUpperCase());
        }

        certificate.setCertificateHash(
                generateHash(
                    certificate.getHolderName()
                    + certificate.getInstitutionName()
                    + certificate.getCourseName()
                    + certificate.getIssueDate()));

        // data may have changed, so the signature must be renewed too
        sign(certificate);

        return repository.save(certificate);
    }

    @Transactional
    public void delete(String certificateId) {

        repository.delete(findByCertificateId(certificateId));
    }

    /**
     * Digitally signs the certificate data. The signature can only be created
     * with the private key held by this service, so nobody can fabricate a
     * certificate that passes verification.
     */
    private void sign(Certificate certificate) {

        String payload = DigitalSignatureService.canonicalPayload(
                certificate.getCertificateId(),
                certificate.getHolderName(),
                certificate.getInstitutionName(),
                certificate.getCourseName(),
                certificate.getIssueDate());

        certificate.setDigitalSignature(signatureService.sign(payload));
        certificate.setSigningKeyId(signatureService.getKeyId());
    }

    private String newUniqueCertificateId() {

        for (int attempt = 0; attempt < 5; attempt++) {

            String candidate =
                    "CERT-" +
                    UUID.randomUUID()
                        .toString()
                        .replace("-", "")
                        .substring(0, 12)
                        .toUpperCase();

            if (!repository.existsByCertificateId(candidate)) {
                return candidate;
            }
        }

        throw new IllegalStateException(
                "Unable to generate a unique certificate ID");
    }

    private String generateHash(String data) {

        try {

            MessageDigest digest =
                    MessageDigest.getInstance(
                            "SHA-256");

            byte[] hash =
                    digest.digest(
                        data.getBytes(
                            StandardCharsets.UTF_8
                        )
                    );

            StringBuilder result =
                    new StringBuilder();

            for (byte b : hash) {

                result.append(
                    String.format(
                        "%02x",
                        b
                    )
                );
            }

            return result.toString();

        } catch (Exception e) {

            throw new IllegalStateException(
                    "Unable to generate certificate hash",
                    e
            );
        }
    }
}