package com.certiverify.certificate.security;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import com.certiverify.certificate.security.RestSecurityErrorHandler;

@Configuration
public class SecurityConfig {

    @Bean
    JwtDecoder jwtDecoder(@Value("${jwt.secret}") String secret) {
        SecretKey key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(key).build();
    }

    /**
     * Maps the "role" claim from the JWT to ROLE_<role> so hasRole(...) works.
     */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            List<GrantedAuthority> authorities = new ArrayList<>();
            String role = jwt.getClaimAsString("role");
            if (role != null && !role.isBlank()) {
                authorities.add(new SimpleGrantedAuthority("ROLE_" + role.trim().toUpperCase()));
            }
            return authorities;
        });
        return converter;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()

                // health probes (Docker / load balancer) and the error dispatch
                .requestMatchers("/actuator/health/**", "/actuator/info", "/error").permitAll()

                // Public: fetch ONE certificate by ID (needed for verification).
                // "/*" matches a single path segment only, so the list
                // endpoint GET /api/certificates stays protected.
                // This also exposes GET /api/certificates/public-key.
                .requestMatchers(HttpMethod.GET, "/api/certificates/*").permitAll()

                // Public: QR code image of one certificate
                .requestMatchers(HttpMethod.GET, "/api/certificates/*/qr").permitAll()

                // Role-based authorization
                .requestMatchers(HttpMethod.DELETE, "/api/certificates/**").hasRole("ADMIN")
                .requestMatchers("/api/certificates/**").hasAnyRole("INSTITUTION", "ADMIN")

                .anyRequest().authenticated())
            .oauth2ResourceServer(oauth2 -> oauth2
                .authenticationEntryPoint(new RestSecurityErrorHandler())
                .accessDeniedHandler(new RestSecurityErrorHandler())
                .jwt(jwt ->
                    jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
        return http.build();
    }
}
