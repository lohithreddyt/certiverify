package com.certiverify.certificate.entity;

import java.time.Instant;

import jakarta.persistence.*;

/**
 * RSA key pair used to digitally sign certificates.
 *
 * The pair is stored in the certificate database so that EVERY instance of
 * Certificate Service (when scaled behind the load balancer) signs with the
 * same key. In production, keep the private key in a secret manager / KMS
 * and supply it through SIGNING_PRIVATE_KEY / SIGNING_PUBLIC_KEY instead.
 */
@Entity
@Table(
    name = "signing_keys",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_signing_key_name", columnNames = "keyName")
    }
)
public class SigningKey {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String keyName;

    /** Base64 X.509 (SubjectPublicKeyInfo) encoding. */
    @Column(nullable = false, length = 2000)
    private String publicKey;

    /** Base64 PKCS#8 encoding. */
    @Column(nullable = false, length = 4000)
    private String privateKey;

    @Column(nullable = false)
    private Instant createdAt;

    public SigningKey() {
    }

    public SigningKey(String keyName, String publicKey, String privateKey) {
        this.keyName = keyName;
        this.publicKey = publicKey;
        this.privateKey = privateKey;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getKeyName() {
        return keyName;
    }

    public String getPublicKey() {
        return publicKey;
    }

    public String getPrivateKey() {
        return privateKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
