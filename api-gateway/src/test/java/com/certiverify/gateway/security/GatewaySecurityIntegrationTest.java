package com.certiverify.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * The gateway is the single entry point, so its security rules are tested with
 * REAL signed tokens: missing, valid, expired, forged and wrong-role.
 * Requests are rejected by the security filter before any routing happens,
 * so no downstream service has to be running.
 */
@SpringBootTest
@ActiveProfiles("test")
class GatewaySecurityIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Value("${jwt.secret}")
    private String secret;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    private static String token(String signingSecret, String role, long expiresInMillis) {

        Date now = new Date();

        return Jwts.builder()
                .subject("user@example.com")
                .claim("role", role)
                .issuedAt(new Date(now.getTime() - 10_000_000))
                .expiration(new Date(now.getTime() + expiresInMillis))
                .signWith(Keys.hmacShaKeyFor(signingSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    @Test
    @DisplayName("protected route without a token -> 401 JSON")
    void protectedRoute_withoutToken_returns401() throws Exception {

        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/applications"));
    }

    @Test
    @DisplayName("expired JWT -> 401 saying the token expired")
    void expiredToken_returns401() throws Exception {

        String expired = token(secret, "INSTITUTION", -3_600_000);

        mockMvc.perform(get("/api/applications").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(containsString("expired")));
    }

    @Test
    @DisplayName("JWT signed with a different secret (forged) -> 401")
    void forgedToken_returns401() throws Exception {

        String forged = token("ADifferentSecretKeyADifferentSecretKey1234", "ADMIN", 3_600_000);

        mockMvc.perform(get("/api/applications").header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Token is invalid."));
    }

    @Test
    @DisplayName("garbage token -> 401")
    void garbageToken_returns401() throws Exception {

        mockMvc.perform(get("/api/certificates").header("Authorization", "Bearer abc.def.ghi"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("INSTITUTION token on a DELETE route -> 403 JSON (only ADMIN may delete)")
    void institutionToken_onDelete_returns403() throws Exception {

        String institution = token(secret, "INSTITUTION", 3_600_000);

        mockMvc.perform(delete("/api/applications/1").header("Authorization", "Bearer " + institution))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(delete("/api/certificates/CERT-1").header("Authorization", "Bearer " + institution))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("token with an unknown role cannot reach applications or the certificate list -> 403")
    void unknownRole_returns403() throws Exception {

        String student = token(secret, "STUDENT", 3_600_000);

        mockMvc.perform(get("/api/applications").header("Authorization", "Bearer " + student))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/certificates").header("Authorization", "Bearer " + student))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("the certificate LIST is protected even though a single certificate is public")
    void certificateList_isProtected() throws Exception {

        mockMvc.perform(get("/api/certificates"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("public paths (health) are not blocked by security")
    void publicPaths_areNotBlocked() throws Exception {

        int status = mockMvc.perform(get("/actuator/health")).andReturn().getResponse().getStatus();

        assertThat(status).isNotIn(401, 403);
    }

    @Test
    @DisplayName("Swagger UI is public")
    void swaggerUi_isPublic() throws Exception {

        assertThat(mockMvc.perform(get("/swagger-ui.html")).andReturn().getResponse().getStatus())
                .isNotIn(401, 403);
    }

    @Test
    @DisplayName("CORS: a configured frontend origin passes the pre-flight request")
    void cors_allowedOrigin_passes() throws Exception {

        mockMvc.perform(options("/api/applications")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
    }

    @Test
    @DisplayName("CORS: an unknown origin is rejected")
    void cors_unknownOrigin_isRejected() throws Exception {

        mockMvc.perform(options("/api/applications")
                        .header("Origin", "http://evil.example.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }
}
