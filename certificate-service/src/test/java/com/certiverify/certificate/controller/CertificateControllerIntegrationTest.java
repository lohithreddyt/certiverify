package com.certiverify.certificate.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.certiverify.certificate.service.DigitalSignatureService;
import com.jayway.jsonpath.JsonPath;

/**
 * Integration test: real Spring context, real security filter chain, real JPA
 * repositories (H2), real signing. Only the JWT token is simulated.
 */
@SpringBootTest
@ActiveProfiles("test")
class CertificateControllerIntegrationTest {

    @Autowired
    private WebApplicationContext context;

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

    /** Issues a certificate as an institution and returns its response body. */
    private String issue(String holder, String institutionName, String course) throws Exception {

        return mockMvc.perform(post("/api/certificates")
                        .with(institution())
                        .param("holderName", holder)
                        .param("institutionName", institutionName)
                        .param("courseName", course))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private static String idOf(String body) {
        return JsonPath.read(body, "$.certificateId");
    }

    // ------------------------------------------------------------- issuing

    @Test
    @DisplayName("POST as INSTITUTION -> 201, Location header and a signed certificate")
    void issue_asInstitution_returns201() throws Exception {

        mockMvc.perform(post("/api/certificates")
                        .with(institution())
                        .param("holderName", "Ravi Kumar")
                        .param("institutionName", "ABC University")
                        .param("courseName", "B.Tech CSE"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/certificates/CERT-")))
                .andExpect(jsonPath("$.certificateId", startsWith("CERT-")))
                .andExpect(jsonPath("$.status").value("VALID"))
                .andExpect(jsonPath("$.certificateHash", matchesPattern("[0-9a-f]{64}")))
                .andExpect(jsonPath("$.digitalSignature").isNotEmpty())
                .andExpect(jsonPath("$.signingKeyId").isNotEmpty());
    }

    @Test
    @DisplayName("POST without a token -> 401 with the standard JSON error body")
    void issue_withoutToken_returns401Json() throws Exception {

        mockMvc.perform(post("/api/certificates")
                        .param("holderName", "Ravi")
                        .param("institutionName", "ABC")
                        .param("courseName", "CSE"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.path").value("/api/certificates"));
    }

    @Test
    @DisplayName("POST with a blank holder name -> 400")
    void issue_withBlankHolder_returns400() throws Exception {

        mockMvc.perform(post("/api/certificates")
                        .with(institution())
                        .param("holderName", "   ")
                        .param("institutionName", "ABC")
                        .param("courseName", "CSE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("holderName must not be blank"));
    }

    @Test
    @DisplayName("POST with a missing parameter -> 400")
    void issue_withMissingParameter_returns400() throws Exception {

        mockMvc.perform(post("/api/certificates")
                        .with(institution())
                        .param("holderName", "Ravi"))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------- reading

    @Test
    @DisplayName("GET one certificate is public (no token needed)")
    void getOne_isPublic() throws Exception {

        String id = idOf(issue("Asha", "Public Uni", "Maths"));

        mockMvc.perform(get("/api/certificates/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.certificateId").value(id))
                .andExpect(jsonPath("$.holderName").value("Asha"));
    }

    @Test
    @DisplayName("GET an unknown certificate -> 404 JSON error")
    void getOne_unknown_returns404() throws Exception {

        mockMvc.perform(get("/api/certificates/{id}", "CERT-DOESNOTEXIST"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Certificate not found: CERT-DOESNOTEXIST"));
    }

    @Test
    @DisplayName("the certificate LIST requires authentication and supports filters")
    void list_requiresAuthentication_andFilters() throws Exception {

        mockMvc.perform(get("/api/certificates"))
                .andExpect(status().isUnauthorized());

        String institutionName = "Filter-" + UUID.randomUUID();
        String id = idOf(issue("Filter Person", institutionName, "Physics"));

        mockMvc.perform(get("/api/certificates")
                        .with(institution())
                        .param("institutionName", institutionName)
                        .param("status", "VALID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[*].certificateId", hasItem(id)));

        mockMvc.perform(get("/api/certificates")
                        .with(institution())
                        .param("institutionName", institutionName)
                        .param("status", "REVOKED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    // ------------------------------------------------------------- updating

    @Test
    @DisplayName("PUT status=REVOKED revokes the certificate")
    void update_revokesCertificate() throws Exception {

        String id = idOf(issue("Revoke Me", "Rev Uni", "Law"));

        mockMvc.perform(put("/api/certificates/{id}", id)
                        .with(institution())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REVOKED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"))
                .andExpect(jsonPath("$.digitalSignature").isNotEmpty());
    }

    @Test
    @DisplayName("PUT with an invalid status -> 400 listing the field error")
    void update_withInvalidStatus_returns400() throws Exception {

        String id = idOf(issue("Bad Status", "Bad Uni", "Art"));

        mockMvc.perform(put("/api/certificates/{id}", id)
                        .with(institution())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"FOO\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.details[0]").value(containsString("status")));
    }

    @Test
    @DisplayName("changing the data changes the hash and the signature")
    void update_changesHashAndSignature() throws Exception {

        String created = issue("Old Name", "Change Uni", "History");
        String id = idOf(created);

        String updated = mockMvc.perform(put("/api/certificates/{id}", id)
                        .with(institution())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"holderName\":\"New Name\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat((String) JsonPath.read(updated, "$.certificateHash"))
                .isNotEqualTo(JsonPath.read(created, "$.certificateHash"));
        assertThat((String) JsonPath.read(updated, "$.digitalSignature"))
                .isNotEqualTo(JsonPath.read(created, "$.digitalSignature"));
    }

    // ------------------------------------------------------------- deleting (roles)

    @Test
    @DisplayName("DELETE as INSTITUTION -> 403, as ADMIN -> 204")
    void delete_isAdminOnly() throws Exception {

        String id = idOf(issue("Delete Me", "Del Uni", "Chemistry"));

        mockMvc.perform(delete("/api/certificates/{id}", id).with(institution()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(delete("/api/certificates/{id}", id))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/certificates/{id}", id).with(admin()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/certificates/{id}", id))
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------- new feature: signatures

    @Test
    @DisplayName("the published public key verifies the signature of an issued certificate")
    void publicKey_verifiesIssuedCertificate() throws Exception {

        String body = issue("Signed Person", "Sign Uni", "Cryptography");

        String keyJson = mockMvc.perform(get("/api/certificates/public-key"))   // no token
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.algorithm").value("SHA256withRSA"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        PublicKey publicKey = KeyFactory.getInstance("RSA").generatePublic(
                new X509EncodedKeySpec(Base64.getDecoder().decode(
                        (String) JsonPath.read(keyJson, "$.publicKey"))));

        String payload = DigitalSignatureService.canonicalPayload(
                JsonPath.read(body, "$.certificateId"),
                JsonPath.read(body, "$.holderName"),
                JsonPath.read(body, "$.institutionName"),
                JsonPath.read(body, "$.courseName"),
                JsonPath.read(body, "$.issueDate"));

        assertThat(DigitalSignatureService.verify(
                payload, JsonPath.read(body, "$.digitalSignature"), publicKey)).isTrue();

        assertThat((String) JsonPath.read(keyJson, "$.keyId"))
                .isEqualTo(JsonPath.read(body, "$.signingKeyId"));
    }

    @Test
    @DisplayName("QR code is public and is a PNG")
    void qrCode_isPublicPng() throws Exception {

        String id = idOf(issue("Qr Person", "Qr Uni", "Design"));

        MvcResult result = mockMvc.perform(get("/api/certificates/{id}/qr", id))   // no token
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andReturn();

        byte[] png = result.getResponse().getContentAsByteArray();
        assertThat(png[1]).isEqualTo((byte) 'P');
        assertThat(png[2]).isEqualTo((byte) 'N');
        assertThat(png[3]).isEqualTo((byte) 'G');
    }

    @Test
    @DisplayName("QR code of an unknown certificate -> 404; absurd size -> 400")
    void qrCode_negativeCases() throws Exception {

        mockMvc.perform(get("/api/certificates/{id}/qr", "CERT-NOPE"))
                .andExpect(status().isNotFound());

        String id = idOf(issue("Qr Two", "Qr Uni", "Design"));

        mockMvc.perform(get("/api/certificates/{id}/qr", id).param("size", "5"))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------- contract (provider side)

    @Test
    @DisplayName("contract: the JSON exposes every field Application and Verification Service read")
    void contract_certificateJsonShape() throws Exception {

        String id = idOf(issue("Contract Person", "Contract Uni", "Testing"));

        mockMvc.perform(get("/api/certificates/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.certificateId").isString())
                .andExpect(jsonPath("$.holderName").isString())
                .andExpect(jsonPath("$.institutionName").isString())
                .andExpect(jsonPath("$.courseName").isString())
                .andExpect(jsonPath("$.issueDate").isString())
                .andExpect(jsonPath("$.certificateHash").isString())
                .andExpect(jsonPath("$.status").isString())
                .andExpect(jsonPath("$.digitalSignature").isString())
                .andExpect(jsonPath("$.signingKeyId").isString());
    }

    @Test
    @DisplayName("contract: the public-key JSON has keyId, algorithm and publicKey")
    void contract_publicKeyJsonShape() throws Exception {

        mockMvc.perform(get("/api/certificates/public-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keyId").isString())
                .andExpect(jsonPath("$.algorithm").isString())
                .andExpect(jsonPath("$.publicKey").isString());
    }
}
