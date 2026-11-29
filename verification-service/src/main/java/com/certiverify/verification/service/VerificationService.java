package com.certiverify.verification.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.stereotype.Service;

import com.certiverify.verification.client.CertificateServiceClient;
import com.certiverify.verification.dto.CertificateResponse;
import com.certiverify.verification.dto.VerificationResponse;

/**
 * A certificate is genuine only if ALL three checks pass:
 *   1. integrity  - the SHA-256 hash recomputed from the data equals the stored hash
 *   2. status     - the certificate has not been revoked
 *   3. authenticity - the RSA digital signature was made by Certificate Service
 */
@Service
public class VerificationService {

    private final CertificateServiceClient certificateServiceClient;
    private final PublicKeyProvider publicKeyProvider;

    public VerificationService(
            CertificateServiceClient certificateServiceClient,
            PublicKeyProvider publicKeyProvider) {

        this.certificateServiceClient = certificateServiceClient;
        this.publicKeyProvider = publicKeyProvider;
    }

    public VerificationResponse verify(String certificateId) {

        // FeignException (404 / 5xx / unreachable) is translated by VerificationExceptionHandler
        CertificateResponse certificate =
                certificateServiceClient.getCertificate(certificateId);

        String calculatedHash = generateHash(
                certificate.getHolderName(),
                certificate.getInstitutionName(),
                certificate.getCourseName(),
                certificate.getIssueDate());

        boolean hashMatches =
                calculatedHash.equalsIgnoreCase(certificate.getCertificateHash());

        boolean statusIsValid =
                "VALID".equalsIgnoreCase(certificate.getStatus());

        String signature = certificate.getDigitalSignature();
        boolean signaturePresent = signature != null && !signature.isBlank();

        boolean signatureValid = false;

        if (signaturePresent) {

            String payload = SignatureVerifier.canonicalPayload(
                    certificate.getCertificateId(),
                    certificate.getHolderName() == null ? null : certificate.getHolderName().trim(),
                    certificate.getInstitutionName() == null ? null : certificate.getInstitutionName().trim(),
                    certificate.getCourseName() == null ? null : certificate.getCourseName().trim(),
                    certificate.getIssueDate());

            signatureValid = SignatureVerifier.verify(
                    payload, signature, publicKeyProvider.get());
        }

        boolean verified = hashMatches && statusIsValid && signatureValid;

        return new VerificationResponse(
                certificate.getCertificateId(),
                certificate.getHolderName(),
                certificate.getInstitutionName(),
                certificate.getCourseName(),
                certificate.getIssueDate(),
                certificate.getCertificateHash(),
                calculatedHash,
                certificate.getStatus(),
                hashMatches,
                statusIsValid,
                signaturePresent,
                signatureValid,
                certificate.getSigningKeyId(),
                verified,
                describe(hashMatches, statusIsValid, signaturePresent, signatureValid));
    }

    private String describe(
            boolean hashMatches,
            boolean statusIsValid,
            boolean signaturePresent,
            boolean signatureValid) {

        if (!hashMatches) {
            return "Certificate data does not match its stored hash - it may have been tampered with.";
        }

        if (!statusIsValid) {
            return "Certificate has been revoked.";
        }

        if (!signaturePresent) {
            return "Certificate carries no digital signature, so its issuer cannot be confirmed.";
        }

        if (!signatureValid) {
            return "Digital signature is invalid - the certificate was not issued by CertiVerify.";
        }

        return "Certificate is authentic: integrity, status and digital signature all check out.";
    }

    private String generateHash(
            String holderName,
            String institutionName,
            String courseName,
            String issueDate) {

        /*
         * Same data and order as Certificate Service.
         */
        String data =
                nullToEmpty(holderName).trim()
                + nullToEmpty(institutionName).trim()
                + nullToEmpty(courseName).trim()
                + nullToEmpty(issueDate);

        try {

            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(data.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException e) {

            throw new IllegalStateException(
                    "Unable to calculate certificate hash", e);
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
