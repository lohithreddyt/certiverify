package com.certiverify.certificate.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

/**
 * Builds a QR code that points to the public verification URL of a
 * certificate, so a printed / PDF certificate can be checked by scanning it.
 */
@Service
public class QrCodeService {

    private static final int MIN_SIZE = 100;
    private static final int MAX_SIZE = 1000;

    private final String publicBaseUrl;

    public QrCodeService(
            @Value("${certiverify.public-base-url:http://localhost:8080}")
            String publicBaseUrl) {

        this.publicBaseUrl = publicBaseUrl.endsWith("/")
                ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1)
                : publicBaseUrl;
    }

    public String verificationUrl(String certificateId) {
        return publicBaseUrl + "/api/verify/" + certificateId;
    }

    public byte[] generatePng(String certificateId, int size) {

        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new IllegalArgumentException(
                    "size must be between " + MIN_SIZE + " and " + MAX_SIZE);
        }

        try {

            BitMatrix matrix = new QRCodeWriter().encode(
                    verificationUrl(certificateId),
                    BarcodeFormat.QR_CODE,
                    size,
                    size,
                    Map.of(EncodeHintType.MARGIN, 1));

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);

            return out.toByteArray();

        } catch (WriterException | IOException e) {

            throw new IllegalStateException("Unable to generate QR code", e);
        }
    }
}
