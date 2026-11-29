package com.certiverify.verification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.certiverify.verification.client.CertificateServiceClient;
import com.certiverify.verification.dto.PublicKeyResponse;
import com.certiverify.verification.support.TestCertificates;

class PublicKeyProviderTest {

    private final CertificateServiceClient client = mock(CertificateServiceClient.class);

    @Test
    @DisplayName("the key is fetched once and then served from the cache")
    void get_cachesTheKey() {

        when(client.getPublicKey()).thenReturn(TestCertificates.issuerPublicKey());
        PublicKeyProvider provider = new PublicKeyProvider(client, 300);

        assertThat(provider.get().getEncoded())
                .isEqualTo(TestCertificates.ISSUER.getPublic().getEncoded());
        provider.get();
        provider.get();

        verify(client, times(1)).getPublicKey();
    }

    @Test
    @DisplayName("with a cache time of 0 the key is re-fetched every time (key rotation)")
    void get_refetchesWhenCacheExpired() {

        when(client.getPublicKey()).thenReturn(TestCertificates.issuerPublicKey());
        PublicKeyProvider provider = new PublicKeyProvider(client, 0);

        provider.get();
        provider.get();

        verify(client, times(2)).getPublicKey();
    }

    @Test
    void get_failsClearlyWhenCertificateServiceSendsAnInvalidKey() {

        when(client.getPublicKey()).thenReturn(new PublicKeyResponse("k", "SHA256withRSA", "QUJD"));
        PublicKeyProvider provider = new PublicKeyProvider(client, 300);

        assertThatThrownBy(provider::get).isInstanceOf(IllegalStateException.class);
    }
}
