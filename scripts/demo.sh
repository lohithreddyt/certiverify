#!/usr/bin/env bash
# End-to-end demonstration through the API gateway.
#   ./scripts/demo.sh                      -> http://localhost:8080
#   BASE=http://<server-ip>:8080 ./scripts/demo.sh
#   ADMIN_EMAIL=... ADMIN_PASSWORD=... ./scripts/demo.sh   (also demonstrates DELETE)
set -u
BASE="${BASE:-http://localhost:8080}"
EMAIL="demo-$(date +%s)@uni.edu"
JSON='Content-Type: application/json'

step() { printf '\n\033[1;36m== %s\033[0m\n' "$1"; }
field() { sed -E "s/.*\"$1\":\"?([^\",}]*)\"?.*/\1/"; }

step "1. Register an institution and log in (JWT)"
curl -s -X POST "$BASE/api/auth/register" -H "$JSON" \
  -d "{\"institutionName\":\"Demo University\",\"email\":\"$EMAIL\",\"password\":\"secret123\"}"; echo
TOKEN=$(curl -s -X POST "$BASE/api/auth/login" -H "$JSON" \
  -d "{\"email\":\"$EMAIL\",\"password\":\"secret123\"}" | field token)
echo "token: ${TOKEN:0:30}..."

step "2. No token -> 401 JSON"
curl -s -i "$BASE/api/applications" | sed -n '1p;/^{/p'

step "3. Submit an application (Application -> Certificate service, signed certificate issued)"
APP=$(curl -s -X POST "$BASE/api/applications" -H "Authorization: Bearer $TOKEN" -H "$JSON" \
  -d '{"applicantName":"Ravi Kumar","institutionName":"Demo University","courseName":"B.Tech CSE"}')
echo "$APP"
CERT=$(echo "$APP" | field certificateId)
APPID=$(echo "$APP" | field id)

step "4. Public verification (no token): hash + status + digital signature"
curl -s "$BASE/api/verify/$CERT"; echo

step "5. The certificate carries its RSA signature; the public key is published"
curl -s "$BASE/api/certificates/$CERT"; echo
curl -s "$BASE/api/certificates/public-key"; echo

step "6. QR code (PNG) for the certificate -> qr-$CERT.png"
curl -s -o "qr-$CERT.png" -w "HTTP %{http_code}, %{size_download} bytes\n" "$BASE/api/certificates/$CERT/qr"

step "7. Application status history"
curl -s "$BASE/api/applications/$APPID/history" -H "Authorization: Bearer $TOKEN"; echo

step "8. Role check: INSTITUTION cannot DELETE -> 403"
curl -s -i -X DELETE "$BASE/api/applications/$APPID" -H "Authorization: Bearer $TOKEN" | sed -n '1p'

step "9. Revoke the certificate, then verify again -> verified=false"
curl -s -X PUT "$BASE/api/certificates/$CERT" -H "Authorization: Bearer $TOKEN" -H "$JSON" \
  -d '{"status":"REVOKED"}' > /dev/null
curl -s "$BASE/api/verify/$CERT"; echo

step "10. Unknown certificate -> 404"
curl -s -i "$BASE/api/verify/CERT-DOESNOTEXIST" | sed -n '1p;/^{/p'

step "11. Load balancing: which instances answer? (run 'docker compose ps' to see replicas)"
for i in 1 2 3 4 5 6; do curl -s -o /dev/null -w "request $i -> HTTP %{http_code}\n" "$BASE/api/verify/$CERT"; done
echo "Eureka dashboard: http://localhost:8761  (CERTIFICATE-SERVICE should list 2 instances)"

if [ -n "${ADMIN_EMAIL:-}" ] && [ -n "${ADMIN_PASSWORD:-}" ]; then
  step "12. ADMIN deletes the application (certificate is revoked first) -> 204"
  ATOKEN=$(curl -s -X POST "$BASE/api/auth/login" -H "$JSON" \
    -d "{\"email\":\"$ADMIN_EMAIL\",\"password\":\"$ADMIN_PASSWORD\"}" | field token)
  curl -s -i -X DELETE "$BASE/api/applications/$APPID" -H "Authorization: Bearer $ATOKEN" | sed -n '1p'
fi
echo; echo "Demo finished."
