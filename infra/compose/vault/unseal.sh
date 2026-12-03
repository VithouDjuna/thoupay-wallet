#!/usr/bin/env bash
source "$(dirname "$0")/../.env"
docker exec thoupay-secret vault operator unseal "${VAULT_UNSEAL_KEY_FIRST:?missing unseal key first in .env}"
docker exec thoupay-secret vault operator unseal "${VAULT_UNSEAL_KEY_SECOND:?missing unseal key second in .env}"
docker exec thoupay-secret vault operator unseal "${VAULT_UNSEAL_KEY_THIRD:?missing unseal key third in .env}"