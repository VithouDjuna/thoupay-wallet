#!/usr/bin/env bash
# Export the running "thoupay" realm into keycloak/import/thoupay-realm.json,
# with every secret removed, so the file is safe to commit.
#
# Removed (Keycloak makes new random ones on import):
#   - realm keys (RSA signing/encryption, HMAC, AES)  -> the "guard's stamp"
#   - client secrets of confidential clients           -> e.g. thoupay-api
#   - identity-provider client secrets, SMTP password  -> none today, here for safety
# Kept on purpose: seed users + password hashes (LOCAL ONLY, never imported in production).
#
# Usage (from anywhere): bash infra/compose/keycloak/export-realm.sh
set -euo pipefail

cd "$(dirname "$0")"
CONTAINER=thoupay-auth
REALM=thoupay
OUT=import/${REALM}-realm.json
JQ_IMAGE=ghcr.io/jqlang/jq:1.7.1

export MSYS_NO_PATHCONV=1   # Git Bash on Windows: don't turn /tmp/... into C:/...

echo "1/3 Exporting realm '$REALM' inside the container..."
docker exec "$CONTAINER" rm -rf /tmp/export
# The export tool starts a mini Keycloak; a different management port avoids
# "Address already in use" on 9000, which the running Keycloak holds.
docker exec "$CONTAINER" /opt/keycloak/bin/kc.sh export \
  --dir /tmp/export --realm "$REALM" --users realm_file \
  --http-management-port=9001 > /dev/null

echo "2/3 Copying out and removing secrets..."
mkdir -p import
docker cp "$CONTAINER:/tmp/export/${REALM}-realm.json" "$OUT.raw"
docker run --rm -i "$JQ_IMAGE" '
  .components["org.keycloak.keys.KeyProvider"] = []
  | .clients |= map(if .publicClient == false then del(.secret) else . end)
  | if .identityProviders then .identityProviders |= map(del(.config.clientSecret)) else . end
  | if .smtpServer then .smtpServer |= del(.password) else . end
' < "$OUT.raw" > "$OUT"
rm "$OUT.raw"

echo "3/3 Checking nothing secret is left..."
if grep -nE '"(privateKey|secret|clientSecret)"' "$OUT"; then
  echo "FAIL: secret-like fields still in $OUT (lines above). Do not commit." >&2
  exit 1
fi
echo "OK: $OUT is ready to review and commit."
