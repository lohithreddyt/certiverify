package com.certiverify.verification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPair;
import java.util.Base64;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.certiverify.verification.support.TestCertificates;

class SignatureVerifierTest {

    private static final KeyPair ISSUER = TestCertificates.ISSUER;

    private static String payload(String course) {
        return SignatureVerifier.canonicalPayload("CERT-1", "Ravi", "ABC", course, "2026-01-01");
    }

    private static String sign(KeyPair keys, String course) {
        return TestCertificates.sign(keys, "CERT-1", "Ravi", "ABC", course, "2026-01-01");
    }

    @Test
    @DisplayName("canonical payload matches the contract vector shared with Certificate Service")
    void canonicalPayload_matchesContractVector() {

        // The SAME literal is asserted in Certificate Service's tests.
        assertThat(SignatureVerifier.canonicalPayload("CERT-1", "A", "B", "C", "2026-01-01"))
                .isEqualTo("v1|6:CERT-1|1:A|1:B|1:C|10:2026-01-01");
    }

    @Test
    void verify_acceptsGenuineSignature() {

        assertThat(SignatureVerifier.verify(payload("CSE"), sign(ISSUER, "CSE"), ISSUER.getPublic()))
                .isTrue();
    }

    @Test
    void verify_rejectsAlteredData() {

        assertThat(SignatureVerifier.verify(payload("MBA"), sign(ISSUER, "CSE"), ISSUER.getPublic()))
                .isFalse();
    }

    @Test
    @DisplayName("verify: a signature from someone else's key is rejected")
    void verify_rejectsForgedSignature() {

        KeyPair attacker = TestCertificates.newKeyPair();

        assertThat(SignatureVerifier.verify(payload("CSE"), sign(attacker, "CSE"), ISSUER.getPublic()))
                .isFalse();
    }

    @Test
    @DisplayName("verify: never throws for broken input")
    void verify_returnsFalseForBadInput() {

        assertThat(SignatureVerifier.verify(payload("CSE"), null, ISSUER.getPublic())).isFalse();
        assertThat(SignatureVerifier.verify(payload("CSE"), "  ", ISSUER.getPublic())).isFalse();
        assertThat(SignatureVerifier.verify(payload("CSE"), "***", ISSUER.getPublic())).isFalse();
        assertThat(SignatureVerifier.verify(payload("CSE"), "QUJD", ISSUER.getPublic())).isFalse();
        assertThat(SignatureVerifier.verify(null, "QUJD", ISSUER.getPublic())).isFalse();
        assertThat(SignatureVerifier.verify(payload("CSE"), "QUJD", null)).isFalse();
    }

    @Test
    void parsePublicKey_roundTrips() {

        String base64 = Base64.getEncoder().encodeToString(ISSUER.getPublic().getEncoded());

        assertThat(SignatureVerifier.parsePublicKey(base64).getEncoded())
                .isEqualTo(ISSUER.getPublic().getEncoded());
    }

    @Test
    void parsePublicKey_rejectsGarbage() {

        assertThatThrownBy(() -> SignatureVerifier.parsePublicKey("not a key"))
                .isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> SignatureVerifier.parsePublicKey("QUJD"))
                .isInstanceOf(IllegalStateException.class);
    }
}
