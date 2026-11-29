package com.certiverify.verification.dto;

/** Mirrors GET /api/certificates/public-key of Certificate Service. */
public class PublicKeyResponse {

    private String keyId;
    private String algorithm;
    private String publicKey;

    public PublicKeyResponse() {
    }

    public PublicKeyResponse(String keyId, String algorithm, String publicKey) {
        this.keyId = keyId;
        this.algorithm = algorithm;
        this.publicKey = publicKey;
    }

    public String getKeyId() {
        return keyId;
    }

    public void setKeyId(String keyId) {
        this.keyId = keyId;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public void setAlgorithm(String algorithm) {
        this.algorithm = algorithm;
    }

    public String getPublicKey() {
        return publicKey;
    }

    public void setPublicKey(String publicKey) {
        this.publicKey = publicKey;
    }
}
