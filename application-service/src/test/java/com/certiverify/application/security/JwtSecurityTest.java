package com.certiverify.application.security;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.certiverify.application.client.CertificateServiceClient;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

/**
 * JWT validation with REAL signed tokens (no mocked authentication):
 * valid, expired, forged (wrong secret), tampered and garbage tokens.
 */
@SpringBootTest
@ActiveProfiles("test")
class JwtSecurityTest {

    @Autowired
    private WebApplicationContext context;

    @Value("${jwt.secret}")
    private String secret;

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

    private static String token(String signingSecret, String role, Instant issuedAt, Instant expiresAt) {

        SecretKey key = new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject("user@example.com")
                .claim("role", role)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();

        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private String validToken(String role) {
        return token(secret, role, Instant.now(), Instant.now().plusSeconds(300));
    }

    @Test
    @DisplayName("a valid INSTITUTION token is accepted")
    void validToken_isAccepted() throws Exception {

        mockMvc.perform(get("/api/applications")
                        .header("Authorization", "Bearer " + validToken("INSTITUTION")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("a valid token whose role is not allowed -> 403")
    void validToken_withUnknownRole_isForbidden() throws Exception {

        mockMvc.perform(get("/api/applications")
                        .header("Authorization", "Bearer " + validToken("STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("an expired token -> 401 that says the token expired")
    void expiredToken_isRejected() throws Exception {

        String expired = token(secret, "INSTITUTION",
                Instant.now().minusSeconds(7200), Instant.now().minusSeconds(3600));

        mockMvc.perform(get("/api/applications").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", containsString("expired")))
                .andExpect(jsonPath("$.message").value(containsString("expired")));
    }

    @Test
    @DisplayName("a token signed with another secret (forged) -> 401")
    void forgedToken_isRejected() throws Exception {

        String forged = token("ADifferentSecretKeyADifferentSecretKey1234", "ADMIN",
                Instant.now(), Instant.now().plusSeconds(300));

        mockMvc.perform(get("/api/applications").header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Token is invalid."));
    }

    @Test
    @DisplayName("a token whose payload was altered after signing -> 401")
    void tamperedToken_isRejected() throws Exception {

        String[] parts = validToken("INSTITUTION").split("\\.");
        String tampered = parts[0] + "." + parts[1] + "A" + "." + parts[2];

        mockMvc.perform(get("/api/applications").header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("garbage in the Authorization header -> 401")
    void garbageToken_isRejected() throws Exception {

        mockMvc.perform(get("/api/applications").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("no Authorization header -> 401 asking for a Bearer token")
    void missingToken_isRejected() throws Exception {

        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.message").value(containsString("Bearer")));
    }
}
