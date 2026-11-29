package com.certiverify.verification.service;

import java.security.PublicKey;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.certiverify.verification.client.CertificateServiceClient;
import com.certiverify.verification.dto.PublicKeyResponse;

/**
 * Fetches the signing public key from Certificate Service and caches it, so a
 * verification does not need an extra network call every time (fast public
 * verification under high load). The cache expires so a rotated key is picked up.
 */
@Component
public class PublicKeyProvider {

    private final CertificateServiceClient client;
    private final Duration cacheTime;

    private PublicKey cachedKey;
    private Instant cachedAt = Instant.MIN;

    public PublicKeyProvider(
            CertificateServiceClient client,
            @Value("${verification.public-key-cache-seconds:300}") long cacheSeconds) {

        this.client = client;
        this.cacheTime = Duration.ofSeconds(cacheSeconds);
    }

    public synchronized PublicKey get() {

        boolean fresh = cachedKey != null
                && Instant.now().isBefore(cachedAt.plus(cacheTime));

        if (!fresh) {

            PublicKeyResponse response = client.getPublicKey();

            cachedKey = SignatureVerifier.parsePublicKey(response.getPublicKey());
            cachedAt = Instant.now();
        }

        return cachedKey;
    }
}
