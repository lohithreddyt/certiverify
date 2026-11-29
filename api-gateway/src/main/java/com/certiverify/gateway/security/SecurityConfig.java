package com.certiverify.gateway.security;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import io.jsonwebtoken.security.Keys;

@Configuration
public class SecurityConfig {

    @Value("${jwt.secret}")
    private String jwtSecret;

    /** Comma separated list of frontend origins allowed to call the gateway. */
    @Value("${cors.allowed-origins}")
    private String allowedOrigins;

    @Bean
    public JwtDecoder jwtDecoder() {

        SecretKey key = Keys.hmacShaKeyFor(
                jwtSecret.getBytes(StandardCharsets.UTF_8)
        );

        return NimbusJwtDecoder
                .withSecretKey(key)
                .build();
    }

    /**
     * Auth Service puts the user's role in a "role" claim (e.g. INSTITUTION).
     * Spring only reads "scope" by default, so map "role" -> ROLE_<role>
     * to make hasRole(...) work.
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {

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

    /**
     * CORS: only the configured frontend origins may call the API from a
     * browser. The gateway is the single entry point, so it is the only
     * place that needs this.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {

        CorsConfiguration config = new CorsConfiguration();

        config.setAllowedOrigins(
                Arrays.stream(allowedOrigins.split(","))
                      .map(String::trim)
                      .filter(origin -> !origin.isEmpty())
                      .toList());

        config.setAllowedMethods(
                List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));

        config.setAllowedHeaders(
                List.of("Authorization", "Content-Type", "Accept"));

        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration("/**", config);

        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http) throws Exception {

        http
            .csrf(csrf -> csrf.disable())

            .cors(Customizer.withDefaults())

            .authorizeHttpRequests(auth -> auth

                // Authentication APIs
                .requestMatchers(
                    "/api/auth/register",
                    "/api/auth/login"
                ).permitAll()

                // Public verification API
                .requestMatchers(
                    "/api/verify/**"
                ).permitAll()

                // Public: read ONE certificate, its public signing key and its
                // QR code ("/*" = a single path segment, so the authenticated
                // list endpoint GET /api/certificates stays protected)
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/certificates/*",
                    "/api/certificates/*/qr"
                ).permitAll()

                // Swagger UI
                .requestMatchers(
                    "/swagger-ui.html",
                    "/swagger-ui/**",
                    "/v3/api-docs/**",
                    "/openapi/**"
                ).permitAll()

                // Health probes + error dispatch. Without "/error" a 503 from
                // a public route (e.g. verification service down) would be
                // reported to the caller as 401.
                .requestMatchers(
                    "/actuator/health/**",
                    "/actuator/info",
                    "/error"
                ).permitAll()

                // Role-based authorization
                // Only ADMIN may delete
                .requestMatchers(
                    HttpMethod.DELETE,
                    "/api/applications/**",
                    "/api/certificates/**"
                ).hasRole("ADMIN")

                // Institutions (and admins) manage applications and certificates
                .requestMatchers(
                    "/api/applications/**",
                    "/api/certificates/**"
                ).hasAnyRole("INSTITUTION", "ADMIN")

                // Everything else requires JWT
                .anyRequest().authenticated()
            )

            .oauth2ResourceServer(
                oauth2 -> oauth2
                    .authenticationEntryPoint(new RestSecurityErrorHandler())
                    .accessDeniedHandler(new RestSecurityErrorHandler())
                    .jwt(jwt ->
                        jwt.jwtAuthenticationConverter(
                            jwtAuthenticationConverter()))
            );

        return http.build();
    }
}
