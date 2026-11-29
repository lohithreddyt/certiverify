# Testing

```bash
cd <module>          # e.g. certificate-service
./mvnw verify        # or: mvn verify      -> runs all tests + JaCoCo coverage
# coverage report: <module>/target/site/jacoco/index.html
```

Tests need **no PostgreSQL and no Eureka**: they use the `test` profile
(`src/test/resources/application-test.*`) with an in-memory H2 database.
Stack: JUnit 5, AssertJ, Mockito, Spring Boot Test, MockMvc, Spring Security Test, JsonPath.

| Module | Unit tests | Integration tests |
|---|---|---|
| certificate-service | `CertificateServiceTest`, `DigitalSignatureServiceTest`, `QrCodeServiceTest`, `JwtRoleMappingTest` | `CertificateControllerIntegrationTest` (real security chain + H2 + real signing; provider-side contract) |
| application-service | `ApplicationServiceTest`, `JwtRoleMappingTest` | `ApplicationControllerIntegrationTest` (Certificate Service mocked), `JwtSecurityTest` (real signed / expired / forged / tampered tokens) |
| verification-service | `VerificationServiceTest`, `SignatureVerifierTest`, `PublicKeyProviderTest` | `VerificationControllerIntegrationTest`, `CertificateServiceContractTest` (real HTTP to a stub Certificate Service through the real Feign client + load balancer, incl. a dead instance) |
| auth-service | `JwtServiceTest`, `AuthServiceTest`, `AdminSeederTest` | `AuthControllerIntegrationTest` (register/login/JWT with H2) |
| api-gateway | `JwtRoleMappingTest` | `GatewaySecurityIntegrationTest` (401/403, expired/forged tokens, role rules, CORS) |
| eureka-server | – | `EurekaServerApplicationTests` (context loads) |

## Positive and negative cases covered
- **Positive:** issue → fetch → verify, role-correct access, login returns a valid JWT, QR PNG, public key verifies signatures.
- **Negative:** no/expired/forged/tampered/garbage token, wrong role (403), validation errors (400), unknown ids (404),
  duplicate email, wrong password, downstream failures (502 / 503), tampered certificate data, revoked certificate,
  forged signature, attacker who recomputes the SHA-256 hash, missing signature.

## Contract testing
Producer and consumers agree on the wire format through:
1. `CertificateControllerIntegrationTest#contract_*` – asserts the JSON fields Certificate Service returns.
2. `CertificateServiceContractTest` – Verification Service's real Feign client reads that JSON shape from a stub over HTTP.
3. A shared **canonical-payload test vector** (`v1|6:CERT-1|1:A|1:B|1:C|10:2026-01-01`) asserted in both
   `DigitalSignatureServiceTest` (producer) and `SignatureVerifierTest` (consumer) - if either side changes the
   signed format, its test fails.
