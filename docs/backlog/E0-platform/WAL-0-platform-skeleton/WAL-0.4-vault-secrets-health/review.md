# WAL-0.4 review

## Design: ✅ built step by step and decided along the way (same as WAL-0.3). Decisions in the PR body.

## Code review, round 1 (2026-12-02, [PR #17](https://github.com/VithouDjuna/thoupay-wallet/pull/17) @ d249286)
CI green (`changes`, `backend`, `verify`). Reviewed one AC (Acceptance Criteria) at a time.

### AC 1: DB password only in Vault and the ignored `.env`: ✅ passes

**Good**
- No secret anywhere in code or in the branch history (checked every commit on the branch, not only the final diff).
- App token goes straight to the git-ignored `.env.app` and is never printed.
- Found and fixed the stale `backend/.env.example` yourself, with a pointer for new members.

**Should fix**
- [x] (2026-12-02: `.env.example` fixed by the developer; runbook init step (default `init` = 5 keys, 3 to unseal) and error row fixed by Claude.) `infra/compose/.env.example:6`: still has one `VAULT_UNSEAL_KEY`, but `unseal.sh:3-5` needs `VAULT_UNSEAL_KEY_FIRST/SECOND/THIRD`. A new member copies the example and the unseal fails. Same stale name in `docs/runbooks/local-platform.md` ("First time" step 3 and the "missing in .env" row). → Do: replace it with the three keys in both places. ✔ Proof: a fresh copy of `.env.example` filled in → `unseal.sh` works.
- [x] (2026-12-02: all values quoted (took 2 tries, first only `PG_USER`); script still runs. Pass-by-name = follow-up.) `infra/compose/vault/vault-setup.sh:24,27`: the DB password and the root token are on the `docker exec` command line, so any process list on your machine shows them while the script runs. They are also unquoted, so a password with a space or `$` breaks the command. → Do: quote them now. Follow-up: pass values by name (`docker exec -e PG_PASSWORD ...`, with `set -a` before `source`), not by value. ✔ Proof: a test password with a space is stored correctly (`vault kv get`).

**Nits**
- [ ] `vault-setup.sh:24`: each run adds a new KV version, and `:27` creates a new 768h token without revoking the old one (already in follow-ups, the AppRole/renewal talk).
