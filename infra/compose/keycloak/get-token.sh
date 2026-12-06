#!/usr/bin/env bash
# LOCAL ONLY. Prints an access token for a test user, by doing the same Authorization Code + PKCE login
# the web apps do (our clients have no password grant: "Direct access grants" is off on purpose).
#
# Usage:   bash infra/compose/keycloak/get-token.sh <username> <password> [client-id] [app-origin]
# Example: TOKEN=$(bash infra/compose/keycloak/get-token.sh customer customer-local)
#          curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/me
# Defaults: client thoupay-customer-web, origin http://localhost:5173 (admin app: thoupay-admin-web http://localhost:5174).
set -euo pipefail

user=${1:?usage: get-token.sh <username> <password> [client-id] [app-origin]}
pass=${2:?password missing}
client=${3:-thoupay-customer-web}
origin=${4:-http://localhost:5173}
kc=${KC_REALM_URL:-http://localhost:8000/realms/thoupay}/protocol/openid-connect

jar=$(mktemp)
trap 'rm -f "$jar"' EXIT

# PKCE: random verifier, challenge = base64url(sha256(verifier)).
verifier=$(head -c 48 /dev/urandom | base64 | tr -d '=+/\n' | cut -c1-64)
challenge=$(printf '%s' "$verifier" | openssl dgst -sha256 -binary | base64 | tr '+/' '-_' | tr -d '=\n')

# 1. Open Keycloak's login page, find the form's URL.
page=$(curl -s -c "$jar" -b "$jar" \
  "$kc/auth?client_id=$client&response_type=code&scope=openid&redirect_uri=$origin/&state=cli&code_challenge=$challenge&code_challenge_method=S256")
action=$(printf '%s' "$page" | grep -o 'action="[^"]*"' | head -1 | sed 's/action="//; s/"$//; s/&amp;/\&/g' || true)
if [ -z "$action" ]; then
  error=$(printf '%s' "$page" | tr '\n' ' ' | grep -o 'class="instruction">[^<]*' | head -1 | sed 's/.*>//' || true)
  echo "No login form. Keycloak said: ${error:-unknown error} (wrong client id, or origin not in the client's redirect URIs?)" >&2
  exit 1
fi

# 2. Post username + password, Keycloak redirects to <origin>/?code=...
location=$(curl -s -o /dev/null -w '%{redirect_url}' -c "$jar" -b "$jar" \
  --data-urlencode "username=$user" --data-urlencode "password=$pass" "$action")
code=$(printf '%s' "$location" | sed -n 's/.*[?&]code=\([^&]*\).*/\1/p')
if [ -z "$code" ]; then
  echo "Login failed for '$user' (wrong password, or the user has a required action). See: docker logs thoupay-auth | grep LOGIN_ERROR" >&2
  exit 1
fi

# 3. Swap the code + verifier for tokens, print only the access token.
response=$(curl -s "$kc/token" -d grant_type=authorization_code -d client_id="$client" \
  -d code="$code" -d redirect_uri="$origin/" -d code_verifier="$verifier")
token=$(printf '%s' "$response" | sed -n 's/.*"access_token":"\([^"]*\)".*/\1/p')
if [ -z "$token" ]; then
  echo "Token exchange failed: $response" >&2
  exit 1
fi
printf '%s\n' "$token"
