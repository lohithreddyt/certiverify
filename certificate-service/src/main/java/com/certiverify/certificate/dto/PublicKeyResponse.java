package com.certiverify.certificate.dto;

/**
 * Public half of the signing key. Verification Service (or anybody else)
 * uses it to check certificate signatures.
 */
public class PublicKeyResponse {

    private final String keyId;
    private final String algorithm;
    private final String publicKey;

    public PublicKeyResponse(String keyId, String algorithm, String publicKey) {
        this.keyId = keyId;
        this.algorithm = algorithm;
        this.publicKey = publicKey;
    }

    public String getKeyId() {
        return keyId;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    /** Base64 X.509 (SubjectPublicKeyInfo). */
    public String getPublicKey() {
        return publicKey;
    }
}
