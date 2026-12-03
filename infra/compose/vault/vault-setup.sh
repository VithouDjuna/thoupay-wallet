#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/../.env"

status=0
docker exec thoupay-secret vault status > /dev/null || status=$?
if [ "$status" -eq 2 ]; then
  echo "Vault is sealed, run unseal.sh first"
  exit 1
elif [ "$status" -ne 0 ]; then
  echo "Vault is down or unreachable"
  exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

docker exec -e VAULT_TOKEN=""${VAULT_ROOT_TOKEN}"" thoupay-secret sh -c '
  if vault secrets list | grep -q "^secret/"; then
    echo "secret/ already enabled, skipping"
  else
    vault secrets enable -path=secret kv-v2
  fi
'
docker exec -e VAULT_TOKEN="${VAULT_ROOT_TOKEN}" thoupay-secret vault kv put secret/thoupay-wallet spring.datasource.username="${PG_USER}" spring.datasource.password="${PG_PASSWORD}"
docker exec -i -e VAULT_TOKEN=""${VAULT_ROOT_TOKEN}"" thoupay-secret vault policy write thoupay-wallet - < "${SCRIPT_DIR}/thoupay-wallet.hcl"

APP_TOKEN=$(docker exec -e VAULT_TOKEN="${VAULT_ROOT_TOKEN}" thoupay-secret vault token create -policy=thoupay-wallet -field=token)
echo "SPRING_CLOUD_VAULT_TOKEN=${APP_TOKEN}" > "${SCRIPT_DIR}/../.env.app"
echo "App token written to infra/compose/.env.app"