#!/usr/bin/env bash
source "$(dirname "$0")/../.env"
docker exec thoupay-secret vault operator unseal "${VAULT_UNSEAL_KEY:?missing in .env}"