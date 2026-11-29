package com.certiverify.certificate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class QrCodeServiceTest {

    private final QrCodeService service = new QrCodeService("https://verify.example.com/");

    @Test
    void verificationUrl_pointsToPublicVerifyEndpoint_withoutDoubleSlash() {

        assertThat(service.verificationUrl("CERT-123"))
                .isEqualTo("https://verify.example.com/api/verify/CERT-123");
    }

    @Test
    void generatePng_returnsAValidPngImage() {

        byte[] png = service.generatePng("CERT-123", 250);

        assertThat(png).hasSizeGreaterThan(100);
        // PNG signature: 0x89 'P' 'N' 'G'
        assertThat(png[0]).isEqualTo((byte) 0x89);
        assertThat(png[1]).isEqualTo((byte) 'P');
        assertThat(png[2]).isEqualTo((byte) 'N');
        assertThat(png[3]).isEqualTo((byte) 'G');
    }

    @Test
    void generatePng_rejectsUnreasonableSizes() {

        assertThatThrownBy(() -> service.generatePng("CERT-123", 10))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> service.generatePng("CERT-123", 5000))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
