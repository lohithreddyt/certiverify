package com.certiverify.certificate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.util.Base64;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.certiverify.certificate.entity.SigningKey;
import com.certiverify.certificate.repository.SigningKeyRepository;

/** Unit tests: RSA signing, key persistence and the canonical payload. */
class DigitalSignatureServiceTest {

    private SigningKeyRepository repository;
    private SigningKeyProvider provider;
    private DigitalSignatureService service;

    @BeforeEach
    void setUp() {
        repository = mock(SigningKeyRepository.class);
        when(repository.findByKeyName("primary")).thenReturn(Optional.empty());
        when(repository.save(any(SigningKey.class))).thenAnswer(call -> call.getArgument(0));

        provider = new SigningKeyProvider(repository, "", "");
        service = new DigitalSignatureService(provider);
    }

    private static String payload(String course) {
        return DigitalSignatureService.canonicalPayload(
                "CERT-1", "Ravi Kumar", "ABC University", course, "2026-01-01");
    }

    @Test
    @DisplayName("a signature made by the service verifies with its public key")
    void signAndVerify_succeeds() {

        String signature = service.sign(payload("B.Tech"));

        assertThat(signature).isNotBlank();
        assertThat(DigitalSignatureService.verify(
                payload("B.Tech"), signature, provider.getPublicKey())).isTrue();
    }

    @Test
    @DisplayName("changing any signed field invalidates the signature")
    void verify_failsWhenDataIsTampered() {

        String signature = service.sign(payload("B.Tech"));

        assertThat(DigitalSignatureService.verify(
                payload("M.Tech"), signature, provider.getPublicKey())).isFalse();
    }

    @Test
    @DisplayName("a signature made with a different key is rejected (forgery)")
    void verify_failsForForgedSignature() throws Exception {

        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair attacker = generator.generateKeyPair();

        java.security.Signature forged = java.security.Signature.getInstance("SHA256withRSA");
        forged.initSign(attacker.getPrivate());
        forged.update(payload("B.Tech").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String forgedSignature = Base64.getEncoder().encodeToString(forged.sign());

        assertThat(DigitalSignatureService.verify(
                payload("B.Tech"), forgedSignature, provider.getPublicKey())).isFalse();
    }

    @Test
    @DisplayName("garbage, blank and null input never throws - it is simply invalid")
    void verify_handlesBadInput() {

        PublicKey key = provider.getPublicKey();

        assertThat(DigitalSignatureService.verify(payload("x"), "%%%not-base64%%%", key)).isFalse();
        assertThat(DigitalSignatureService.verify(payload("x"), "QUJD", key)).isFalse();
        assertThat(DigitalSignatureService.verify(payload("x"), null, key)).isFalse();
        assertThat(DigitalSignatureService.verify(null, "QUJD", key)).isFalse();
        assertThat(DigitalSignatureService.verify(payload("x"), "QUJD", null)).isFalse();
    }

    @Test
    @DisplayName("canonical payload matches the shared contract vector")
    void canonicalPayload_matchesContractVector() {

        // The SAME literal is asserted in Verification Service's tests.
        assertThat(DigitalSignatureService.canonicalPayload(
                "CERT-1", "A", "B", "C", "2026-01-01"))
                .isEqualTo("v1|6:CERT-1|1:A|1:B|1:C|10:2026-01-01");
    }

    @Test
    @DisplayName("canonical payload cannot be made ambiguous by a '|' in a name")
    void canonicalPayload_isUnambiguous() {

        String first = DigitalSignatureService.canonicalPayload("1", "A|B", "C", "D", "E");
        String second = DigitalSignatureService.canonicalPayload("1", "A", "B|C", "D", "E");

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    @DisplayName("the key pair is created once and then reused")
    void provider_createsKeyOnlyOnce() {

        service.sign("a");
        service.sign("b");

        verify(repository, times(1)).save(any(SigningKey.class));
    }

    @Test
    @DisplayName("a second instance loads the stored key, so both sign with the same key")
    void provider_reusesStoredKey_acrossInstances() {

        ArgumentCaptor<SigningKey> saved = ArgumentCaptor.forClass(SigningKey.class);
        service.sign("a");
        verify(repository).save(saved.capture());

        SigningKeyRepository sharedDatabase = mock(SigningKeyRepository.class);
        when(sharedDatabase.findByKeyName("primary")).thenReturn(Optional.of(saved.getValue()));

        SigningKeyProvider otherInstance = new SigningKeyProvider(sharedDatabase, "", "");

        assertThat(otherInstance.getKeyId()).isEqualTo(provider.getKeyId());
        assertThat(otherInstance.getPublicKeyBase64()).isEqualTo(provider.getPublicKeyBase64());
    }

    @Test
    @DisplayName("keys supplied through configuration are used instead of the database")
    void provider_prefersConfiguredKeys() throws Exception {

        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair configured = generator.generateKeyPair();

        SigningKeyRepository unused = mock(SigningKeyRepository.class);

        SigningKeyProvider fromConfig = new SigningKeyProvider(
                unused,
                Base64.getEncoder().encodeToString(configured.getPrivate().getEncoded()),
                Base64.getEncoder().encodeToString(configured.getPublic().getEncoded()));

        assertThat(fromConfig.getPublicKey().getEncoded()).isEqualTo(configured.getPublic().getEncoded());
        verify(unused, times(0)).findByKeyName(any());
    }

    @Test
    @DisplayName("an invalid configured key fails fast with a clear message")
    void provider_rejectsInvalidConfiguredKey() {

        SigningKeyProvider broken = new SigningKeyProvider(
                mock(SigningKeyRepository.class), "bm90LWEta2V5", "bm90LWEta2V5");

        assertThatThrownBy(broken::getKeyId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not a valid RSA key pair");
    }
}
