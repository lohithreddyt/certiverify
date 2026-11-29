package com.certiverify.verification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.certiverify.verification.client.CertificateServiceClient;
import com.certiverify.verification.dto.CertificateResponse;
import com.certiverify.verification.dto.VerificationResponse;
import com.certiverify.verification.support.TestCertificates;

import feign.FeignException;

/** Unit tests of the three checks: hash, status and digital signature. */
class VerificationServiceTest {

    private CertificateServiceClient client;
    private PublicKeyProvider keyProvider;
    private VerificationService service;

    @BeforeEach
    void setUp() {
        client = mock(CertificateServiceClient.class);
        keyProvider = mock(PublicKeyProvider.class);
        when(keyProvider.get()).thenReturn(TestCertificates.ISSUER.getPublic());
        service = new VerificationService(client, keyProvider);
    }

    private VerificationResponse verify(CertificateResponse certificate) {
        when(client.getCertificate(certificate.getCertificateId())).thenReturn(certificate);
        return service.verify(certificate.getCertificateId());
    }

    @Test
    @DisplayName("a genuine certificate is verified")
    void genuineCertificate_isVerified() {

        VerificationResponse result = verify(TestCertificates.genuine());

        assertThat(result.isVerified()).isTrue();
        assertThat(result.isHashMatches()).isTrue();
        assertThat(result.isStatusIsValid()).isTrue();
        assertThat(result.isSignaturePresent()).isTrue();
        assertThat(result.isSignatureValid()).isTrue();
        assertThat(result.getMessage()).startsWith("Certificate is authentic");
        assertThat(result.getHolderName()).isEqualTo("Ravi Kumar");
        assertThat(result.getStoredHash()).isEqualTo(result.getCalculatedHash());
    }

    @Test
    @DisplayName("data changed in the database without updating the hash -> rejected")
    void alteredData_isRejected() {

        CertificateResponse certificate = TestCertificates.genuine();
        certificate.setHolderName("Someone Else");

        VerificationResponse result = verify(certificate);

        assertThat(result.isVerified()).isFalse();
        assertThat(result.isHashMatches()).isFalse();
        assertThat(result.getMessage()).contains("tampered");
    }

    @Test
    @DisplayName("an attacker who also recomputes the hash is still caught by the signature")
    void alteredDataWithRecomputedHash_isRejectedBySignature() {

        CertificateResponse certificate = TestCertificates.genuine();
        certificate.setHolderName("Someone Else");
        // SHA-256 needs no secret, so a forger can fix the hash ...
        certificate.setCertificateHash(TestCertificates.hash(
                "Someone Else", "ABC University", "B.Tech CSE", "2026-01-15"));

        VerificationResponse result = verify(certificate);

        // ... but cannot fix the signature without the private key.
        assertThat(result.isHashMatches()).isTrue();
        assertThat(result.isSignatureValid()).isFalse();
        assertThat(result.isVerified()).isFalse();
        assertThat(result.getMessage()).contains("signature is invalid");
    }

    @Test
    @DisplayName("a certificate fabricated and signed with the attacker's own key -> rejected")
    void forgedCertificate_isRejected() {

        CertificateResponse forged = TestCertificates.genuine();
        forged.setCertificateId("CERT-FORGED0001");
        forged.setDigitalSignature(TestCertificates.sign(
                TestCertificates.newKeyPair(), "CERT-FORGED0001",
                "Ravi Kumar", "ABC University", "B.Tech CSE", "2026-01-15"));

        VerificationResponse result = verify(forged);

        assertThat(result.isVerified()).isFalse();
        assertThat(result.isSignatureValid()).isFalse();
    }

    @Test
    @DisplayName("a certificate without any signature cannot be verified")
    void unsignedCertificate_isRejected() {

        CertificateResponse certificate = TestCertificates.genuine();
        certificate.setDigitalSignature(null);

        VerificationResponse result = verify(certificate);

        assertThat(result.isSignaturePresent()).isFalse();
        assertThat(result.isVerified()).isFalse();
        assertThat(result.getMessage()).contains("no digital signature");
    }

    @Test
    @DisplayName("a revoked certificate is rejected even though hash and signature are fine")
    void revokedCertificate_isRejected() {

        CertificateResponse certificate = TestCertificates.genuine();
        certificate.setStatus("REVOKED");

        VerificationResponse result = verify(certificate);

        assertThat(result.isHashMatches()).isTrue();
        assertThat(result.isSignatureValid()).isTrue();
        assertThat(result.isStatusIsValid()).isFalse();
        assertThat(result.isVerified()).isFalse();
        assertThat(result.getMessage()).contains("revoked");
    }

    @Test
    void statusComparison_ignoresCase() {

        CertificateResponse certificate = TestCertificates.genuine();
        certificate.setStatus("valid");

        assertThat(verify(certificate).isVerified()).isTrue();
    }

    @Test
    @DisplayName("an unknown certificate: the 404 from Certificate Service is passed on")
    void unknownCertificate_propagatesNotFound() {

        when(client.getCertificate("CERT-NOPE")).thenThrow(TestCertificates.feign(404));

        assertThatThrownBy(() -> service.verify("CERT-NOPE"))
                .isInstanceOf(FeignException.NotFound.class);
    }
}
