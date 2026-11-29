package com.certiverify.application.controller;

import static com.certiverify.application.support.TestData.certificate;
import static com.certiverify.application.support.TestData.feign;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.certiverify.application.client.CertificateServiceClient;
import com.certiverify.application.dto.CertificateUpdateRequest;
import com.jayway.jsonpath.JsonPath;

/**
 * Integration test of the Application Service: real security chain, real JPA
 * (H2) and real controllers. Only the remote Certificate Service is mocked.
 */
@SpringBootTest
@ActiveProfiles("test")
class ApplicationControllerIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private CertificateServiceClient certificateClient;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    private static RequestPostProcessor institution() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_INSTITUTION"));
    }

    private static RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private static String body(String applicant, String institution, String course) {
        return "{\"applicantName\":\"" + applicant + "\","
             + "\"institutionName\":\"" + institution + "\","
             + "\"courseName\":\"" + course + "\"}";
    }

    private void certificateServiceIssues(String certificateId) {
        when(certificateClient.generateCertificate(anyString(), anyString(), anyString()))
                .thenReturn(certificate(certificateId, "VALID"));
    }

    /** Creates an application and returns its id. */
    private long createApplication(String institutionName) throws Exception {

        String response = mockMvc.perform(post("/api/applications")
                        .with(institution())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Ravi Kumar", institutionName, "B.Tech CSE")))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    @Test
    @DisplayName("POST -> 201 + Location; the certificate is issued through Certificate Service")
    void create_returns201AndLinksCertificate() throws Exception {

        certificateServiceIssues("CERT-AAA111");

        mockMvc.perform(post("/api/applications")
                        .with(institution())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Ravi Kumar", "ABC University", "B.Tech CSE")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/applications/")))
                .andExpect(jsonPath("$.status").value("VALID"))
                .andExpect(jsonPath("$.certificateId").value("CERT-AAA111"));

        verify(certificateClient).generateCertificate("Ravi Kumar", "ABC University", "B.Tech CSE");
    }

    @Test
    @DisplayName("POST without a token -> 401 JSON and Certificate Service is never called")
    void create_withoutToken_returns401() throws Exception {

        mockMvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("A", "B", "C")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").isNotEmpty());

        org.mockito.Mockito.verifyNoInteractions(certificateClient);
    }

    @Test
    @DisplayName("POST with missing fields -> 400 and a list of field errors")
    void create_withInvalidBody_returns400() throws Exception {

        mockMvc.perform(post("/api/applications")
                        .with(institution())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicantName\":\"\",\"institutionName\":\"ABC\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.details", hasSize(2)));
    }

    @Test
    @DisplayName("POST with malformed JSON -> 400")
    void create_withMalformedJson_returns400() throws Exception {

        mockMvc.perform(post("/api/applications")
                        .with(institution())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request body is missing or malformed"));
    }

    @Test
    @DisplayName("Certificate Service unavailable -> 503, and the application is kept as FAILED")
    void create_whenCertificateServiceDown_returns503_andKeepsFailedApplication() throws Exception {

        String institutionName = "Down-" + UUID.randomUUID();
        when(certificateClient.generateCertificate(anyString(), anyString(), anyString()))
                .thenThrow(feign(503));

        mockMvc.perform(post("/api/applications")
                        .with(institution())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Ravi", institutionName, "CSE")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));

        mockMvc.perform(get("/api/applications")
                        .with(institution())
                        .param("institutionName", institutionName))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("FAILED"));
    }

    @Test
    @DisplayName("Certificate Service returns an error -> 502")
    void create_whenCertificateServiceErrors_returns502() throws Exception {

        when(certificateClient.generateCertificate(anyString(), anyString(), anyString()))
                .thenThrow(feign(500));

        mockMvc.perform(post("/api/applications")
                        .with(institution())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("A", "B", "C")))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value(containsString("HTTP 500")));
    }

    @Test
    void getById_unknown_returns404() throws Exception {

        mockMvc.perform(get("/api/applications/{id}", 987654321L).with(institution()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Application not found with id 987654321"));
    }

    @Test
    @DisplayName("GET by id and GET history return what create stored")
    void getByIdAndHistory_afterCreate() throws Exception {

        certificateServiceIssues("CERT-HIST01");
        long id = createApplication("History-" + UUID.randomUUID());

        mockMvc.perform(get("/api/applications/{id}", id).with(institution()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.certificateId").value("CERT-HIST01"));

        mockMvc.perform(get("/api/applications/{id}/history", id).with(institution()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].newStatus").value("PROCESSING"))
                .andExpect(jsonPath("$[1].newStatus").value("VALID"));
    }

    @Test
    @DisplayName("PUT updates the application and the linked certificate")
    void update_updatesApplicationAndCertificate() throws Exception {

        certificateServiceIssues("CERT-UPD001");
        long id = createApplication("Update-" + UUID.randomUUID());

        mockMvc.perform(put("/api/applications/{id}", id)
                        .with(institution())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Ravi K", "ABC University", "B.Tech AI")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicantName").value("Ravi K"))
                .andExpect(jsonPath("$.courseName").value("B.Tech AI"));

        verify(certificateClient).updateCertificate(eq("CERT-UPD001"), any(CertificateUpdateRequest.class));
    }

    @Test
    @DisplayName("DELETE is ADMIN-only: INSTITUTION -> 403, ADMIN -> 204 and the certificate is revoked")
    void delete_isAdminOnly() throws Exception {

        certificateServiceIssues("CERT-DEL001");
        long id = createApplication("Delete-" + UUID.randomUUID());

        mockMvc.perform(delete("/api/applications/{id}", id).with(institution()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(delete("/api/applications/{id}", id).with(admin()))
                .andExpect(status().isNoContent());

        verify(certificateClient).updateCertificate(eq("CERT-DEL001"), any(CertificateUpdateRequest.class));

        mockMvc.perform(get("/api/applications/{id}", id).with(admin()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("a token without any role cannot use the API -> 403")
    void tokenWithoutRole_isForbidden() throws Exception {

        mockMvc.perform(get("/api/applications").with(jwt()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("health endpoint is public (used by Docker / load balancer)")
    void health_isPublic() throws Exception {

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }
}
