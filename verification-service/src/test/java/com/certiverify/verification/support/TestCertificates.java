package com.certiverify.verification.support;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.util.Base64;
import java.util.HexFormat;

import com.certiverify.verification.dto.CertificateResponse;
import com.certiverify.verification.dto.PublicKeyResponse;
import com.certiverify.verification.service.SignatureVerifier;

import feign.FeignException;
import feign.Request;
import feign.Response;

/**
 * Builds certificates exactly the way Certificate Service issues them
 * (SHA-256 hash + RSA signature), so the tests need no running service.
 */
public final class TestCertificates {

    /** The "CertiVerify" issuer key pair used throughout the tests. */
    public static final KeyPair ISSUER = newKeyPair();

    private TestCertificates() {
    }

    public static KeyPair newKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String hash(String holder, String institution, String course, String issueDate) {
        try {
            String data = holder.trim() + institution.trim() + course.trim() + issueDate;
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String sign(KeyPair keys, String id, String holder, String institution,
                              String course, String issueDate) {
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(keys.getPrivate());
            signature.update(SignatureVerifier
                    .canonicalPayload(id, holder, institution, course, issueDate)
                    .getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** A genuine certificate: correct hash, VALID, signed by {@link #ISSUER}. */
    public static CertificateResponse genuine() {

        CertificateResponse certificate = new CertificateResponse();
        certificate.setCertificateId("CERT-GENUINE01");
        certificate.setHolderName("Ravi Kumar");
        certificate.setInstitutionName("ABC University");
        certificate.setCourseName("B.Tech CSE");
        certificate.setIssueDate("2026-01-15");
        certificate.setStatus("VALID");
        certificate.setCertificateHash(hash("Ravi Kumar", "ABC University", "B.Tech CSE", "2026-01-15"));
        certificate.setDigitalSignature(sign(ISSUER, "CERT-GENUINE01", "Ravi Kumar",
                "ABC University", "B.Tech CSE", "2026-01-15"));
        certificate.setSigningKeyId("test-key");
        return certificate;
    }

    public static PublicKeyResponse issuerPublicKey() {
        return new PublicKeyResponse(
                "test-key",
                "SHA256withRSA",
                Base64.getEncoder().encodeToString(ISSUER.getPublic().getEncoded()));
    }

    /** Certificate service's JSON for a certificate, as it is sent over HTTP. */
    public static String json(CertificateResponse c) {
        return "{\"id\":1,"
             + "\"certificateId\":\"" + c.getCertificateId() + "\","
             + "\"holderName\":\"" + c.getHolderName() + "\","
             + "\"institutionName\":\"" + c.getInstitutionName() + "\","
             + "\"courseName\":\"" + c.getCourseName() + "\","
             + "\"issueDate\":\"" + c.getIssueDate() + "\","
             + "\"certificateHash\":\"" + c.getCertificateHash() + "\","
             + "\"status\":\"" + c.getStatus() + "\","
             + "\"digitalSignature\":\"" + c.getDigitalSignature() + "\","
             + "\"signingKeyId\":\"" + c.getSigningKeyId() + "\"}";
    }

    public static String publicKeyJson(PublicKeyResponse key) {
        return "{\"keyId\":\"" + key.getKeyId() + "\","
             + "\"algorithm\":\"" + key.getAlgorithm() + "\","
             + "\"publicKey\":\"" + key.getPublicKey() + "\"}";
    }

    /** A FeignException with the given HTTP status, as Feign itself would create it. */
    public static FeignException feign(int status) {

        Request request = Request.create(
                Request.HttpMethod.GET,
                "http://CERTIFICATE-SERVICE/api/certificates/x",
                java.util.Collections.emptyMap(),
                null,
                StandardCharsets.UTF_8,
                null);

        Response response = Response.builder()
                .status(status)
                .reason("test")
                .request(request)
                .headers(java.util.Collections.emptyMap())
                .build();

        return FeignException.errorStatus("CertificateServiceClient#call", response);
    }
}
