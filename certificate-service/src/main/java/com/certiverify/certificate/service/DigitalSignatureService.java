package com.certiverify.certificate.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Base64;

import org.springframework.stereotype.Service;

/**
 * Signs certificate data with RSA (SHA256withRSA).
 *
 * A SHA-256 hash only proves the data was not changed; it does not prove WHO
 * issued it, because anyone can compute a hash. A signature can only be
 * produced by the holder of the private key, so a forged certificate cannot
 * pass verification.
 */
@Service
public class DigitalSignatureService {

    public static final String ALGORITHM = "SHA256withRSA";

    private final SigningKeyProvider keys;

    public DigitalSignatureService(SigningKeyProvider keys) {
        this.keys = keys;
    }

    /** Returns the Base64 signature of the canonical payload. */
    public String sign(String payload) {

        try {

            Signature signature = Signature.getInstance(ALGORITHM);
            signature.initSign(keys.getPrivateKey());
            signature.update(payload.getBytes(StandardCharsets.UTF_8));

            return Base64.getEncoder().encodeToString(signature.sign());

        } catch (GeneralSecurityException e) {

            throw new IllegalStateException("Unable to sign certificate", e);
        }
    }

    public static boolean verify(
            String payload,
            String signatureBase64,
            PublicKey publicKey) {

        if (payload == null || signatureBase64 == null || publicKey == null) {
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

    public String getKeyId() {
        return keys.getKeyId();
    }

    public String getPublicKeyBase64() {
        return keys.getPublicKeyBase64();
    }

    /**
     * Unambiguous text that is signed. Every field is length-prefixed so that
     * values such as "A|B" + "C" and "A" + "B|C" can never produce the same
     * payload. Verification Service builds the identical string.
     *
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
}
