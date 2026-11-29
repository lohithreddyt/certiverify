#!/bin/bash
# Bootstrap: install Docker, fetch the code, start the stack.
# Output is logged to /var/log/certiverify-bootstrap.log
set -euxo pipefail
exec > >(tee /var/log/certiverify-bootstrap.log) 2>&1

dnf install -y docker git
systemctl enable --now docker

# Docker Compose v2 plugin
mkdir -p /usr/local/lib/docker/cli-plugins
curl -fsSL "https://github.com/docker/compose/releases/download/v2.29.7/docker-compose-linux-x86_64" \
  -o /usr/local/lib/docker/cli-plugins/docker-compose
chmod +x /usr/local/lib/docker/cli-plugins/docker-compose

git clone --branch "${repo_branch}" --depth 1 "${repo_url}" /opt/certiverify
cd /opt/certiverify

cat > .env <<'ENVFILE'
DB_USERNAME=postgres
DB_PASSWORD=${db_password}
JWT_SECRET=${jwt_secret}
ADMIN_EMAIL=${admin_email}
ADMIN_PASSWORD=${admin_password}
PUBLIC_BASE_URL=${public_base}
CORS_ALLOWED_ORIGINS=${public_base}
ENVFILE
chmod 600 .env

docker compose up -d --build
