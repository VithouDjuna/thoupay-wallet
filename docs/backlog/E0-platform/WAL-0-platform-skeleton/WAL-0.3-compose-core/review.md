# WAL-0.3 review

## Design: ✅ Approved (2026-11-29)
Built step by step and decided along the way (agreed 2026-11-28). Decisions recorded in `design.md` (local, git-ignored).

## ✅ Approved (2026-11-29, PR #14 @ b833b52)
CI green (`changes`, `backend`, `verify`). All Must fix + Should fix done and proved. Also missing + nits = optional follow-ups.
Merge: mark ready, **squash** as `chore(WAL-0.3): Docker Compose core profile` (no full stop).

## Code review, round 1 (2026-11-29, [PR #14](https://github.com/VithouDjuna/thoupay-wallet/pull/14) @ adeb202)
CI green (`changes`, `backend`, `verify`). AC 1–4 ✅ proved in chat (proofs in the PR body).

**Good**
- Two real pushbacks, both accepted by the PO: dropped empty profiles, changed the AC 1 wording for a sealed Vault.
- "Proved, not changed": sealed → unhealthy shown; `PG_PORT=5433` tested; caught the app running Flyway in the `postgres` database.
- Spotted Keycloak at 97 % of its limit yourself, and the fix was memory, not a restart policy.

### Must fix (merge gate)
- [x] (2026-11-29: Refs + Decisions table added; copied from design.md, not own words, OK for the gate.) PR #14 body: no `Refs`, no Decisions. `design.md` is git-ignored, so the PR is the only place a reviewer sees them. → Do: add `Refs WAL-0.3` + 3–5 one-line Decisions (Keycloak DB on the same Postgres, Vault normal mode + manual init, `disable_mlock`, Keycloak 1G, AC 1 / profiles pushback). Remove "(paste into the PR)" from the heading. ✔ Proof: the PR page.
- [x] (2026-11-29: renamed to `chore(WAL-0.3): Docker Compose core profile`. Claude admitted WAL-0.2 used `feat` for CI; rule now: `chore` for infra/tooling.) PR #14 title: `feat(WAL-0.3): design: Docker Compose…`. It's infra, and not only design. → Do: `chore(WAL-0.3): Docker Compose core profile`. Squash merge with that title. ✔ Proof: one commit on `main` with that message.

### Should fix
- [x] (2026-11-29: all 3 on `127.0.0.1`; proved `curl 127.0.0.1:8200` ✅, `curl <wifi-ip>:8200` ❌.) `infra/compose/docker-compose.yaml:10,38,65`: ports are published on **all** network interfaces. On café Wi-Fi anyone can reach Vault (TLS off) and Postgres. → Do: `127.0.0.1:8200:8200` (same for 5432 and 8000). ✔ Proof: `docker ps` shows `127.0.0.1:8200->8200/tcp`.
- [x] (2026-11-29: `-h 127.0.0.1` added; only `pgdata` removed + `up -d` → Keycloak healthy, no "does not exist" in its log. Saw the socket file `.s.PGSQL.5432` hands-on.) `infra/compose/docker-compose.yaml:12`: `pg_isready` without `-h` checks the Unix socket. During first init the image runs a temporary socket-only server, so Postgres can report healthy **before** `01-create-auth-database.sql` has run, and Keycloak may start too early. → Do: `pg_isready -h 127.0.0.1 -U … -d …`. ✔ Proof: `down -v` + `up -d`, Keycloak never logs `database "thoupay_auth" does not exist`.
- [x] (2026-11-29: moved to WAL-0.5 by the developer, added to its ticket scope.) `infra/compose/docker-compose.yaml:43-44`: Keycloak logs in with the Postgres superuser, so it can read and drop the wallet database. → Do (can be a WAL-0.5 follow-up): own user `keycloak` that owns only `thoupay_auth`, created in the init script. ✔ Proof: as `keycloak`, `psql -d thoupay` → permission denied.
- [x] (2026-11-29: shebang, `:?` guard inline, no `-it`, quoted. Proved: key commented out → "missing in .env"; first try had an extra `}` → Vault "not valid base64", fixed. `set -euo pipefail` skipped, the guard covers the real failure. Runbook now says `bash`.) `infra/compose/vault/unseal.sh:1-2`: no shebang, no error handling, `-it` fails without a terminal ("the input device is not a TTY"), unquoted key. If the key is empty, Vault silently asks for it interactively. → Do: `#!/usr/bin/env bash`, `set -euo pipefail`, `: "${VAULT_UNSEAL_KEY:?missing in .env}"`, `docker exec thoupay-secret vault operator unseal "$VAULT_UNSEAL_KEY"`. ✔ Proof: with the key removed from `.env`, the script stops with "missing in .env".
- [x] (2026-11-29: reason given: "wanted to write it myself". Restored; first try had `!.env.example,` (comma) so both examples were ignored, hidden because already tracked. Caught with `git check-ignore --no-index -v`, fixed. `.env`, `.env.local` ignored; both `.env.example` not.) `.gitignore:19-20`: `.env.*` + `!.env.example` was replaced by two exact paths. `.env.local`, `.env.prod` etc. can now be committed, and `.env` was already ignored everywhere (the line has no `/`). Why did you change it? → Do: put back `.env.*` and `!.env.example`, and drop the two path lines and `backend/.gitignore`'s `.env`. ✔ Proof: `git check-ignore -v infra/compose/.env.local` matches; `git status` still shows both `.env.example`.

### Also missing
- No `restart:` policy. Fine locally (decided as a risk in the design). Decide again for k8s (WAL-0.x / Phase 3).
- `infra/compose/.env.example:3`: `PG_PORT=` has no comment, so a teammate doesn't know it's optional or that `SPRING_DATASOURCE_URL` must change with it. Empty works, because `:-` treats empty as unset. → Do: add a one-line comment.

### Nits
- `infra/compose/docker-compose.yaml:23`: Postgres 18 recommends mounting `/var/lib/postgresql` (not `…/18/docker`), so a major upgrade keeps its data in the same volume.
- `infra/compose/docker-compose.yaml:73-77`, `:50-54`: no `timeout` on the Vault/Keycloak healthchecks (default 30 s). Add `timeout: 5s` like Postgres.
- `config.hcl`: mixed `=` alignment (`ui=true` vs `tls_disable        =`). Run one format.
- Every new file ends without a final newline.
- Commit `7336660`: the message doesn't match its diff (fine after the squash).
