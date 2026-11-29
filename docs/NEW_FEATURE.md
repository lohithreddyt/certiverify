# New feature: tamper-proof digital signatures + QR verification

**Problem.** The original design stored a SHA-256 hash of the certificate data. A hash proves the data did not
change *relative to the stored hash*, but anyone who can write to the database (or who fabricates a record) can
simply recompute the hash. It does not prove **who issued** the certificate - which is exactly what
CertiVerify must guarantee ("prevent fraudulent credential generation").

**Solution (integrated in the existing microservices).**

| Service | Change |
|---|---|
| certificate-service | Signs every certificate with **RSA-2048 / SHA256withRSA** over a canonical payload (`certificateId`, holder, institution, course, issue date). Signature + key id stored on the certificate; re-signed on update. New public endpoints: `GET /api/certificates/public-key`, `GET /api/certificates/{id}/qr` (PNG). |
| verification-service | Fetches (and caches) the public key via Feign through Eureka and checks the signature. A certificate is **verified only if** hash matches **and** status is VALID **and** signature is valid. Response now explains the result (`message`, `signaturePresent`, `signatureValid`). |
| api-gateway | Exposes the public-key and QR endpoints without a token. |

**Why it works.** The private key never leaves Certificate Service. Verification Service holds only the public key,
so it can check but never create signatures. A forger who edits a record *and* recomputes the hash still fails
(`VerificationServiceTest#alteredDataWithRecomputedHash_isRejectedBySignature`).

**Multi-instance safe.** All replicas load the same key pair from the database (or from `SIGNING_*` env vars),
so load-balanced instances produce signatures any instance's public key can verify.

**QR code.** The QR encodes `<PUBLIC_BASE_URL>/api/verify/<certificateId>`; print it on the certificate and anyone can
scan to verify.

**Demo.** `./scripts/demo.sh` (steps 4-6 and 9).

**Compatibility note.** Certificates issued before this feature have no signature, so they verify as *false*
("no digital signature") until they are updated once via `PUT /api/certificates/{id}` (which signs them).

**Known limits.** With the default setup the private key sits in the certificate database; use `SIGNING_PRIVATE_KEY`
(ideally from a secret manager/KMS) in production. Key rotation is not implemented (single key `primary`).
