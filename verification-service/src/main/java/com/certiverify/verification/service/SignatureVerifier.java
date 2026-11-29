package com.certiverify.verification.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Checks the RSA signature that Certificate Service attached to a certificate.
 * Only the PUBLIC key is needed, so this service can never create a signature.
 */
public final class SignatureVerifier {

    public static final String ALGORITHM = "SHA256withRSA";

    private SignatureVerifier() {
    }

    /**
     * Must stay identical to DigitalSignatureService.canonicalPayload in
     * Certificate Service (covered by a contract test in both services).
     * Example: v1|6:CERT-1|1:A|1:B|1:C|10:2026-01-01
     */
    public static String canonicalPayload(
            String certificateId,
            String holderName,
            String institutionName,
            String courseName,
            String issueDate) {

        StringBuilder payload = new StringBuilder("v1");

        for (String field : new String[] {
                certificateId, holderName, institutionName, courseName, issueDate }) {

            String value = field == null ? "" : field;
            payload.append('|').append(value.length()).append(':').append(value);
        }

        return payload.toString();
    }

    public static PublicKey parsePublicKey(String base64X509) {

        try {

            return KeyFactory.getInstance("RSA").generatePublic(
                    new X509EncodedKeySpec(Base64.getDecoder().decode(base64X509)));

        } catch (GeneralSecurityException | IllegalArgumentException e) {

            throw new IllegalStateException("Public key received from Certificate Service is invalid", e);
        }
    }

    /** Returns false (never throws) for a missing, malformed or wrong signature. */
    public static boolean verify(
            String payload,
            String signatureBase64,
            PublicKey publicKey) {

        if (payload == null || signatureBase64 == null
                || signatureBase64.isBlank() || publicKey == null) {
            return false;
        }

        try {

            Signature signature = Signature.getInstance(ALGORITHM);
            signature.initVerify(publicKey);
            signature.update(payload.getBytes(StandardCharsets.UTF_8));

            return signature.verify(Base64.getDecoder().decode(signatureBase64));

        } catch (GeneralSecurityException | IllegalArgumentException e) {

            return false;
        }
    }
}
