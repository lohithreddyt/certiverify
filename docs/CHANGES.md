# Changes made after the Review 1 gap analysis

## REST API (rubric 2)
- application-service: added PUT `/{id}`, DELETE `/{id}`, GET `/{id}/history`, list filters; POST now returns 201 + Location
- certificate-service: added PUT, DELETE, authenticated list with filters; POST now returns 201 + Location
- certificate-service: partial-update DTO with validation (`@Valid`)
- Global exception handlers (consistent JSON error body; 400/404/409/502/503) in application, certificate, auth
- `RuntimeException("not found")` replaced by `ResourceNotFoundException` (404)

## Security (rubric 3)
- JWT `role` claim mapped to `ROLE_*` (JwtAuthenticationConverter) in gateway, application, certificate
- Role rules: INSTITUTION/ADMIN for create/read/update, ADMIN only for DELETE (gateway + services)
- CORS configured at the gateway (origins from `CORS_ALLOWED_ORIGINS`)
- Certificate list endpoint is no longer public (only `GET /api/certificates/{id}` is)
- ADMIN account seeded only from `ADMIN_EMAIL` / `ADMIN_PASSWORD`
- DB username/password now overridable via `DB_USERNAME` / `DB_PASSWORD`

## Database (rubric 4)
- New entity `ApplicationStatusHistory` (many-to-one -> `CertificateApplication`, one-to-many back)
- Derived query methods (status / institution filters, `existsByCertificateId`)
- Transaction handling: `create()` no longer wraps a remote call in a local transaction; failures are recorded as FAILED
- `@Transactional` / `readOnly` on service methods; certificate IDs checked for uniqueness

## Microservices (rubric 1)
- Verification service now returns 404 only for a real "not found"; 503 when Certificate Service is down; 502 otherwise
- Feign connect/read timeouts in application + verification service

## Documentation / team (rubric 5)
- Root README, `.env.example`, `.gitignore`, `docs/TEAM_CONTRIBUTIONS.md` (template to fill with real data)

---
# Changes made after the Review 2 / Final Review rubric gap analysis

## Testing (Review 2 rubric 4, Final rubric 3)
- Replaced the empty `contextLoads()` tests: unit tests (Mockito/AssertJ), integration tests (Spring Boot Test + MockMvc + H2),
  contract tests and positive/negative JWT tests in every module - see `docs/TESTING.md`
- `test` profile (H2, Eureka off) so `mvn test` needs no PostgreSQL/Eureka; JaCoCo coverage in every pom

## JWT / security / gateway (Review 2 rubrics 2, 3)
- Uniform JSON 401 (missing / invalid / **expired** token) and 403 responses in gateway, application and certificate services
- `/error` and `/actuator/health` are public (previously a 503 on a public route would have been reported as 401)
- Gateway now permits `GET /api/certificates/{id}` as documented in the README (it was blocked)
- Verification retries on the next instance; application-service maps 503 correctly; faster Eureka registry refresh;
  instances register by IP so scaled containers are reachable and distinct

## New feature (Final rubric 2) - see `docs/NEW_FEATURE.md`
- RSA digital signature on certificates, public-key endpoint, QR code endpoint, signature-aware verification
- Verification logic moved out of the controller into `VerificationService` (+ exception advice, DTOs)

## Deployment (Final rubric 4) - see `docs/DEPLOYMENT.md`
- Dockerfile for every service (multi-stage, non-root, healthcheck), `docker-compose.yml` with PostgreSQL and 2 replicas
- Terraform (AWS EC2 + security group + Elastic IP, generated secrets), GitHub Actions CI, `scripts/demo.sh`
- Spring Boot Actuator health endpoints in every service
