package com.certiverify.certificate.service;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import com.certiverify.certificate.entity.SigningKey;
import com.certiverify.certificate.repository.SigningKeyRepository;

/**
 * Supplies the RSA key pair used for signing.
 *
 * Order of preference:
 *   1. SIGNING_PRIVATE_KEY + SIGNING_PUBLIC_KEY environment variables
 *      (Base64 PKCS#8 / X.509) - recommended for production;
 *   2. the key pair stored in the database (created on first use, shared by
 *      every instance of this service).
 */
@Component
public class SigningKeyProvider {

    private static final Logger log = LoggerFactory.getLogger(SigningKeyProvider.class);

    static final String KEY_NAME = "primary";

    private final SigningKeyRepository repository;
    private final String configuredPrivateKey;
    private final String configuredPublicKey;

    private KeyPair keyPair;
    private String keyId;

    public SigningKeyProvider(
            SigningKeyRepository repository,
            @Value("${signing.private-key:}") String configuredPrivateKey,
            @Value("${signing.public-key:}") String configuredPublicKey) {

        this.repository = repository;
        this.configuredPrivateKey = configuredPrivateKey;
        this.configuredPublicKey = configuredPublicKey;
    }

    public PrivateKey getPrivateKey() {
        return keyPair().getPrivate();
    }

    public PublicKey getPublicKey() {
        return keyPair().getPublic();
    }

    /** Base64 X.509 encoding of the public key (safe to publish). */
    public String getPublicKeyBase64() {
        return Base64.getEncoder().encodeToString(getPublicKey().getEncoded());
    }

    /** Short fingerprint that identifies the key (first 16 hex chars of SHA-256). */
    public String getKeyId() {
        keyPair();
        return keyId;
    }

    private synchronized KeyPair keyPair() {

        if (keyPair == null) {
            keyPair = load();
            keyId = fingerprint(keyPair.getPublic());
            log.info("Certificate signing key ready (keyId={})", keyId);
        }

        return keyPair;
    }

    private KeyPair load() {

        if (!configuredPrivateKey.isBlank() && !configuredPublicKey.isBlank()) {
            return decode(configuredPublicKey.trim(), configuredPrivateKey.trim());
        }

        SigningKey stored = repository
                .findByKeyName(KEY_NAME)
                .orElseGet(this::createAndStore);

        return decode(stored.getPublicKey(), stored.getPrivateKey());
    }

    private SigningKey createAndStore() {

        try {

            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair generated = generator.generateKeyPair();

            return repository.save(new SigningKey(
                    KEY_NAME,
                    Base64.getEncoder().encodeToString(generated.getPublic().getEncoded()),
                    Base64.getEncoder().encodeToString(generated.getPrivate().getEncoded())));

        } catch (DataIntegrityViolationException e) {

            // another instance created the key at the same moment - use theirs
            return repository.findByKeyName(KEY_NAME)
                    .orElseThrow(() -> new IllegalStateException(
                            "Unable to create or load the signing key", e));

        } catch (NoSuchAlgorithmException e) {

            throw new IllegalStateException("RSA is not available", e);
        }
    }

    static KeyPair decode(String publicBase64, String privateBase64) {

        try {

            KeyFactory factory = KeyFactory.getInstance("RSA");

            PublicKey publicKey = factory.generatePublic(
                    new X509EncodedKeySpec(Base64.getDecoder().decode(publicBase64)));

            PrivateKey privateKey = factory.generatePrivate(
                    new PKCS8EncodedKeySpec(Base64.getDecoder().decode(privateBase64)));

            return new KeyPair(publicKey, privateKey);

        } catch (NoSuchAlgorithmException | InvalidKeySpecException | IllegalArgumentException e) {

            throw new IllegalStateException("Signing key is not a valid RSA key pair", e);
        }
    }

    static String fingerprint(PublicKey publicKey) {

        try {

            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(publicKey.getEncoded());

            return HexFormat.of().formatHex(digest).substring(0, 16);

        } catch (NoSuchAlgorithmException e) {

            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
