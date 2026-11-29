package com.certiverify.application.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

/** The "role" claim of the JWT must become ROLE_<role> so hasRole(...) works. */
class JwtRoleMappingTest {

    private final JwtAuthenticationConverter converter =
            new SecurityConfig().jwtAuthenticationConverter();

    private Jwt jwtWithRole(String role) {

        Jwt.Builder builder = Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject("user@example.com")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60));

        if (role != null) {
            builder.claim("role", role);
        }

        return builder.build();
    }

    @Test
    void roleClaim_becomesRolePrefixedAuthority() {

        assertThat(converter.convert(jwtWithRole("ADMIN")).getAuthorities())
                .extracting(Object::toString)
                .anyMatch(authority -> authority.equals("ROLE_ADMIN"));
    }

    @Test
    void roleClaim_isNormalisedToUpperCase() {

        assertThat(converter.convert(jwtWithRole(" institution ")).getAuthorities())
                .extracting(Object::toString)
                .anyMatch(authority -> authority.equals("ROLE_INSTITUTION"));
    }

    @Test
    void tokenWithoutRole_hasNoAuthorities() {

        assertThat(converter.convert(jwtWithRole(null)).getAuthorities())
                .extracting(Object::toString)
                .noneMatch(authority -> authority.startsWith("ROLE_"));
    }
}
