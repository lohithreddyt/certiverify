# Deployment Guide (Docker, Docker Compose, Terraform on AWS)

## 1. Run everything locally with Docker

```bash
cp .env.example .env            # edit DB_PASSWORD and JWT_SECRET (>= 32 chars)
docker compose up -d --build    # builds 6 images, starts PostgreSQL + all services
docker compose ps               # every container should become "healthy"
```

| URL | What |
|---|---|
| http://localhost:8080 | API gateway (the only public entry point) |
| http://localhost:8080/swagger-ui.html | Aggregated Auth, Application, Certificate, and Verification APIs |
| http://localhost:8761 | Eureka dashboard |

Swagger UI fetches each service's OpenAPI document through the Gateway and Eureka. Use the
**Select a definition** menu to choose a service; the relative API server URL keeps **Try it out**
requests on the Gateway host instead of exposing internal Docker addresses.

`certificate-service`, `application-service` and `verification-service` start with **2 replicas**
each (`deploy.replicas` in `docker-compose.yml`). Scale further at any time:

```bash
docker compose up -d --scale certificate-service=3 --scale verification-service=4
```

Then open the Eureka dashboard: each service lists all of its instances.

Run the scripted demonstration: `./scripts/demo.sh` (set `ADMIN_EMAIL`/`ADMIN_PASSWORD` in `.env` and
export the same values to also demo the ADMIN delete).

### How load balancing works
1. Every instance registers with Eureka by IP (`eureka.instance.prefer-ip-address=true`).
2. The gateway routes use `lb://SERVICE-NAME`; Spring Cloud LoadBalancer picks an instance round-robin
   (instance list refreshed every 10 s).
3. Application → Certificate and Verification → Certificate calls use Feign with the same load balancer.
4. Verification retries idempotent GET calls (3 attempts); each retry goes to the **next** instance, so
   a crashed instance does not fail a request. Try it: `docker stop <one certificate-service container>`
   and keep calling `/api/verify/<id>` — it keeps answering 200.

### Signing key
By default the RSA key pair used to sign certificates is generated once and stored in the certificate
database, so all replicas share it. To keep the private key out of the database, generate one and put
it in `.env`:

```bash
openssl genrsa -out key.pem 2048
openssl pkcs8 -topk8 -nocrypt -in key.pem -outform DER | base64 -w0   # -> SIGNING_PRIVATE_KEY
openssl rsa -in key.pem -pubout -outform DER | base64 -w0            # -> SIGNING_PUBLIC_KEY
```

## 2. Deploy to AWS with Terraform

Prerequisites: AWS credentials configured (`aws configure`), Terraform >= 1.5, and the project pushed to a
GitHub repository that the server can clone (public, or use a deploy-token URL).

```bash
cd infra/terraform
cp terraform.tfvars.example terraform.tfvars   # set repo_url (and optionally key_name, admin_*)
terraform init
terraform plan
terraform apply
```

Terraform creates: a security group (port 8080, optional SSH), an Elastic IP, and one encrypted EC2
instance (Amazon Linux 2023). Its bootstrap script installs Docker, clones the repo, writes `.env` with
**randomly generated** `JWT_SECRET` / `DB_PASSWORD`, and runs `docker compose up -d --build`.

After ~8–10 minutes the output `gateway_url` is the working public URL:

```bash
curl "$(terraform output -raw gateway_url)/actuator/health"
BASE=$(terraform output -raw gateway_url) ../../scripts/demo.sh
terraform destroy      # remove everything when finished (avoids charges)
```

If the site is not up, SSH in (set `key_name`) and read `/var/log/certiverify-bootstrap.log`.

### Azure
The same containers run unchanged on Azure (e.g. an Azure VM with Docker Compose, or Azure Container
Apps with the six images from `docker compose build` pushed to Azure Container Registry). The Terraform
in this repository targets AWS only.

## 3. CI

`.github/workflows/ci.yml` runs `mvn verify` (tests + JaCoCo coverage) for every module, then builds
all Docker images, starts the stack and checks the gateway health endpoint.

## Production hardening checklist (not done here)
- HTTPS (put an ALB or Caddy/nginx with a certificate in front of port 8080).
- Move the signing key to AWS KMS / Secrets Manager.
- Managed database (RDS) instead of the PostgreSQL container; Flyway migrations instead of `ddl-auto=update`.
- Rate limiting on the public `/api/verify/**` endpoint.
