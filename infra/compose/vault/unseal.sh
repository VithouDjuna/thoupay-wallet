source "$(dirname "$0")/../.env"
docker exec -it thoupay-secret vault operator unseal ${VAULT_UNSEAL_KEY}