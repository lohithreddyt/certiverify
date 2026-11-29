package com.certiverify.verification.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.certiverify.verification.client.CertificateServiceClient;
import com.certiverify.verification.dto.CertificateResponse;
import com.certiverify.verification.support.TestCertificates;

/**
 * Integration test: real controller, service, signature checking and
 * exception handling. Only the HTTP call to Certificate Service is mocked.
 */
@SpringBootTest
@ActiveProfiles("test")
class VerificationControllerIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private CertificateServiceClient certificateClient;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        when(certificateClient.getPublicKey()).thenReturn(TestCertificates.issuerPublicKey());
    }

    @Test
    @DisplayName("GET /api/verify/{id} of a genuine certificate -> 200 verified=true (no token needed)")
    void verify_genuine_returnsVerifiedTrue() throws Exception {

        CertificateResponse certificate = TestCertificates.genuine();
        when(certificateClient.getCertificate("CERT-GENUINE01")).thenReturn(certificate);

        mockMvc.perform(get("/api/verify/{id}", "CERT-GENUINE01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.hashMatches").value(true))
                .andExpect(jsonPath("$.statusIsValid").value(true))
                .andExpect(jsonPath("$.signaturePresent").value(true))
                .andExpect(jsonPath("$.signatureValid").value(true))
                .andExpect(jsonPath("$.holderName").value("Ravi Kumar"))
                .andExpect(jsonPath("$.message").value("Certificate is authentic: integrity, status and digital signature all check out."));
    }

    @Test
    @DisplayName("a tampered certificate -> 200 verified=false")
    void verify_tampered_returnsVerifiedFalse() throws Exception {

        CertificateResponse certificate = TestCertificates.genuine();
        certificate.setCourseName("PhD Quantum Physics");
        when(certificateClient.getCertificate("CERT-GENUINE01")).thenReturn(certificate);

        mockMvc.perform(get("/api/verify/{id}", "CERT-GENUINE01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(false))
                .andExpect(jsonPath("$.hashMatches").value(false))
                .andExpect(jsonPath("$.signatureValid").value(false));
    }

    @Test
    @DisplayName("a revoked certificate -> verified=false")
    void verify_revoked_returnsVerifiedFalse() throws Exception {

        CertificateResponse certificate = TestCertificates.genuine();
        certificate.setStatus("REVOKED");
        when(certificateClient.getCertificate("CERT-GENUINE01")).thenReturn(certificate);

        mockMvc.perform(get("/api/verify/{id}", "CERT-GENUINE01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(false))
                .andExpect(jsonPath("$.statusIsValid").value(false));
    }

    @Test
    @DisplayName("unknown certificate -> 404")
    void verify_unknown_returns404() throws Exception {

        when(certificateClient.getCertificate(anyString())).thenThrow(TestCertificates.feign(404));

        mockMvc.perform(get("/api/verify/{id}", "CERT-NOPE"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Certificate is invalid or not found"));
    }

    @Test
    @DisplayName("Certificate Service answers 503 -> 503 (not 404)")
    void verify_certificateServiceUnavailable_returns503() throws Exception {

        when(certificateClient.getCertificate(anyString())).thenThrow(TestCertificates.feign(503));

        mockMvc.perform(get("/api/verify/{id}", "CERT-ANY"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Certificate service is unavailable. Please try again later."));
    }

    @Test
    @DisplayName("Certificate Service answers 500 -> 502 Bad Gateway")
    void verify_certificateServiceError_returns502() throws Exception {

        when(certificateClient.getCertificate(anyString())).thenThrow(TestCertificates.feign(500));

        mockMvc.perform(get("/api/verify/{id}", "CERT-ANY"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value("Certificate service returned an error (HTTP 500)"));
    }
}
