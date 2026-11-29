# Current discussion (2026-11-29)

## Now: WAL-0.3 Docker Compose `core` profile (in progress), learning break for Keycloak + Vault
Branch `feature/WAL-0.3-compose-core`. File: `infra/compose/docker-compose.yaml`.

### Done
- **Postgres** (committed `12fbf33`): `postgres:18.1-alpine`, profile `core`, 512M limit, named volume `pgdata`,
  credentials from ignored `.env` + committed `infra/compose/.env.example`, healthcheck `pg_isready -U $${POSTGRES_USER} -d $${POSTGRES_DB}`.
  Proved: healthy; `down`/`up` keeps a test table, `down -v` removes it (AC 3 behaviour, runbook still to write). Uses ~60 MB.
- **Keycloak** (committed `62965c0`): `keycloak/keycloak:26.8.2`, `start-dev`, port `8000:8080`, 512M limit,
  bootstrap admin from `.env`, `KC_HEALTH_ENABLED`, bash `/dev/tcp` healthcheck on port 9000 (proved it can fail).
  Data in database `thoupay_auth` on the same Postgres (init script `db/init/01-create-auth-database.sql`).
  `depends_on: postgres: condition: service_healthy`.
- **Decision (for design.md):** Keycloak DB = separate database on the same Postgres (saves memory for AC 4; if Postgres is down the wallet is down anyway).
  Note: `design.md` still says "separate Postgres container". Update it when writing the design.

### Learning break (2026-11-29)
- The developer asked to learn Keycloak and Vault before continuing. Notes written: `docs/learning/keycloak-and-vault/`
  (`README.md` overview, `vault-basics.md`, `keycloak-basics.md`). They are reading them now.
- **Claude's mistake, corrected:** Claude told them to add Vault in dev mode (`server -dev`, `VAULT_DEV_ROOT_TOKEN_ID`).
  Their own `design.md` says **normal mode with a volume** (AC 3: data must survive `down`/`up`) + an unseal script reading the key from `.env`.
  Told them in chat; `vault-basics.md` Part 9 explains why their design is right.
- They asked good questions: where `server -dev` comes from, and why Vault needs a listen address when Postgres/Keycloak didn't (default listen address differs per app).

- **Switched to learning by chat** (2026-11-29): the developer skips parts of long docs. Vault concepts taught in chat with a phone analogy
  (PIN = unseal key, Face ID = token, each app decides what you may open = policy). Understood: encrypt, sealed, init (once, key shown once),
  unseal (every start), token, policy, dev vs normal mode. Not yet: Spring Cloud Vault + how the app gets its token (WAL-0.4), Keycloak (WAL-0.5).
  Learning finished for now; development resumed.
- **Docker concepts in chat** (2026-11-29): the developer uses Docker daily but couldn't explain it. What worked: Java (image = class,
  container = object, volume = a reference to data outside the object) and rooms in a house (network = hallway with door names,
  port = window to the outside). Too abstract / didn't land: VM comparison tables, food-court story, Dockerfile→image→container chain.
  Can now explain image, container, volume, network, ports, and why IntelliJ uses `localhost:5432` but Keycloak uses `postgres:5432`.
- **Keycloak concepts in chat** (2026-11-29): Keycloak checks the password (backend never sees it); token = hotel key card; signature = official
  school stamp (the backend checks it itself, no call to Keycloak); what's on the token (who/role/expiry, readable but not changeable);
  short expiry + refresh token, and a blocked user keeps access until expiry; realm (`master` vs `thoupay`); client (= a registered app;
  understood once explained as "Keycloak only sends the token back to a registered app's address"); role, 401 vs 403. All check questions right.
  Initially thought the backend calls Keycloak per request (corrected). Not yet: login flow/PKCE details, the issuer trap (WAL-0.5 Q1),
  Spring role mapping (WAL-0.5).

- **Vault (in progress, not committed yet):** `hashicorp/vault:2.2.2`, `thoupay-secret`, 128M, `8200:8200`, `command: server`,
  bind mount `./vault/config.hcl:/vault/config/config.hcl:ro`, named volume `vaultdata:/vault/file`.
  `config.hcl`: `ui`, `api_addr`/`cluster_addr` (top level), `disable_mlock = true`, tcp listener `[::]:8200` TLS off, `storage "raft"` path `/vault/file`.
  Running: `vault status` = Initialized false, Sealed true. Problems met and fixed: mlock must be set (chose `true`: local, raft, small memory → **Decision for design.md**);
  `/vault/data` permission denied (new folder owned by root, Vault runs as `vault`) → used `/vault/file` + deleted the empty old volume.
  Learned: HCL = Vault's config format; 8200 clients vs 8201 Vault-to-Vault; raft vs file (kept simple: both save to a folder);
  bind mount ("use my file") vs named volume ("Docker, keep this for me"); `:ro`; image default = dev mode; mlock/swap (desk + filing cabinet analogy worked);
  `VAULT_ADDR` (CLI defaults to https).

- Vault init done (1 share / threshold 1, key + root token in `.env`). Restart → Initialized true (volume works), Sealed true.
  `VAULT_ADDR: http://127.0.0.1:8200` in compose env. Healthcheck `['CMD', 'vault', 'status']` (exit 0 unsealed, 2 sealed, 1 error).
  **Proved:** unhealthy while sealed, healthy after unseal, unhealthy again after restart.
  Learned: exit codes / `echo $?`; healthcheck runs inside the container like `docker exec`; `CMD` = you split words, `CMD-SHELL` = `sh -c` splits;
  `bash -c` = "run this text"; quotes glue words into one item ("executable file not found in $PATH"). Hands-on `docker exec` experiments made it click.

- **Unseal script done + committed by developer:** `infra/compose/vault/unseal.sh` = `source "$(dirname "$0")/../.env"` + `docker exec -it thoupay-secret vault operator unseal ${VAULT_UNSEAL_KEY}`.
  Run on the laptop (Git Bash), not in the container. Proved: unseals; works from repo root too. `infra/compose/.env.example` has `VAULT_UNSEAL_KEY=`, `VAULT_ROOT_TOKEN=`.
  Mistakes met and fixed: tried `entrypoint: ['sh','unseal.sh']` (replaces the image entrypoint, Vault never starts; unseal must come after start, from outside);
  `source .env` under `sh` searches `$PATH` (needs a `/`); `../.env` is relative to the current folder, not the script.
  Nit for review: `-it` not needed in a script.
- **Open for AC 1 (raise when we get there):** on a clean clone Vault is uninitialized + sealed, so it can't be `healthy` within 3 min
  without manual init/unseal. Let the developer spot the conflict and push back (AC wording vs reality).

- **Placeholders dropped (developer's pushback, accepted by PO):** Compose has no empty profiles; adding them with real services
  in WAL-0.6/0.7/Phase 4 avoids confusing the team. Ticket updated. Decision for design.md.

- **AC 1 test (clean, `down -v` + `up -d`):** Postgres + Keycloak healthy, Vault unhealthy (uninitialized + sealed), as expected.
  Developer chose option A (change the AC: healthy after `up -d` + documented init/unseal). Reason: each teammate's Vault makes its own key/token,
  a person must save them. Claude added: auto-init (C) would store the unseal key automatically = what Vault protects. Ticket AC 1 updated.
  Decision for design.md. Note: `down -v` wiped Vault, so the old key/token in `.env` are dead; re-init needed.

- **AC 1 ✅ passed:** clean `down -v` + `up -d`: Postgres + Keycloak healthy (Keycloak slowest, ~1 min, observed via `docker ps`);
  Vault re-initialized (new key/token in `.env`) + `unseal.sh` → all 3 healthy. Paste this proof into the PR.

- **AC 2 ✅ passed:** app started from IntelliJ; first it used the default `postgres` database (URL from the IntelliJ run config,
  not in the repo). Caught by checking `flyway_schema_history` in `thoupay` (didn't exist). Developer changed the URL to `/thoupay`;
  proof: `psql -d thoupay -c "select version, success from flyway_schema_history;"` → `1 | t`.
  Developer is adding `backend/.env.example` (`SPRING_DATASOURCE_URL/USERNAME/PASSWORD`) + `.gitignore` changes, staged, not committed yet.
  Leftover: old Flyway table + `pay_wallet` schema in the `postgres` database (harmless, can drop).
  Learned: `psql -c` = run one query; one server holds several databases.

- **AC 4 ✅ passed:** first snapshot ~640 MiB total, but Keycloak at 498.6/512 MiB (97%). Developer spotted it. Learned: over limit = OOMKilled (137);
  no `restart:` set (default `no`) → stays stopped; restart alone = crash loop (CrashLoopBackOff). Developer proposed Keycloak 1 GiB ✅ and Postgres 512→128;
  Claude pushed back on Postgres (idle 93 MiB ≠ peak, default `shared_buffers` 128 MB, DB OOM takes everything down, not needed: 1664 MiB fits). Kept 512M.
  After `up -d` (recreates only changed containers): auth 625/1024, db 93/512, secret 45/128 → ~763 MiB total, limits sum 1664 MiB.
  **Drill seed:** Keycloak grew from 499 to 625 MiB just because the limit grew (JVM sizes heap from the container limit). Don't explain; use in the heap drill.
  Restart policy not decided; mention in review as a Should-fix question, not a blocker.

- **AC 3 runbook ✅ written by Claude** (developer asked: "pls do this for me"): `docs/runbooks/local-platform.md` → "Docker Compose: start, stop and reset"
  (first time + Vault init/unseal, daily commands + data table, inspect commands, usual failures from this session).

- **Edge cases answered:** app on host from IntelliJ (debugging); host = `localhost:5432`, in Compose = `postgres:5432`.
  Port in use: first idea "change the port in the committed file" → asked about teammates → `"${PG_PORT:-5432}:5432"` + optional `PG_PORT` in `.env.example`.
  First wrote `${PG_PORT}` without default (fixed). **Proved:** `PG_PORT=5433` → `docker ps` showed 5433; knew the datasource URL must change too; reverted. Runbook row updated.
- Developer committed everything (`7336660`, `a6b7f25`, `a096d6b`, `0d2bdd6`). Nit: `7336660` message didn't match its diff (told them; later messages fine).
  Review note: `.gitignore` swapped `.env.*` + `!.env.example` for `backend/.env` + `infra/compose/.env` (`.env` still ignored everywhere; `.env.local` etc. no longer).
- **design.md complete** (Claude wrote it from the chats: decisions, AC proofs, risks). It is **git-ignored on purpose** (root `.gitignore`), so it's local only, not committed.

- **PR #14 opened (draft) @ adeb202**, CI green. Body has only the AC proof table. **Review round 1 written:** `WAL-0.3-compose-core/review.md`.
  Must fix (merge gate): PR body Refs + Decisions (design.md is git-ignored, so the PR is the only place), title → `chore(WAL-0.3): Docker Compose core profile`.
  Should fix: ports on `127.0.0.1`, `pg_isready -h 127.0.0.1` (init race), Keycloak own DB user (can be WAL-0.5), `unseal.sh` hardening, `.gitignore` `.env.*` revert (asked why).
  Note: `gh` CLI is not installed; Claude read the PR via the public GitHub API (PowerShell `Invoke-RestMethod`).

- **Review round 1 worked through (2026-11-29), all Must + Should fix done**, each proved: PR body/title; ports on `127.0.0.1` (curl LAN ip fails);
  `pg_isready -h 127.0.0.1` (saw the socket file; only `pgdata` removed to test first start); Keycloak DB user → WAL-0.5 scope; `unseal.sh`
  (shebang, `:?` guard, no `-it`, quoted; extra `}` bug found); `.gitignore` restored (comma bug caught with `check-ignore --no-index`).
  Analogies that worked: restaurant back door vs front door (socket vs TCP), window facing street vs own room (0.0.0.0 vs 127.0.0.1).
  PR body Decisions were copied from design.md word for word (OK for the gate; watch "own words" next time).
  Open: `.env` has `PG_PORT=5433` again (asked twice, no answer). Also-missing/nits left as optional follow-ups.

### Next step
1. Developer pushes (11 commits ahead), CI green, marks PR #14 ready, squash merges as `chore(WAL-0.3): Docker Compose core profile`. Then WAL-0.4.

### Small leftovers
- WAL-0.5 ticket/design Q1 mention `localhost:8080` for Keycloak; it's now on `8000`. Fix the wording when WAL-0.5 starts.
- AC 3 test PR #12 comment in `BackendApplication` on `main`: remove in a later code PR.
- Old stopped containers (`thoupaydb`, random names) can be cleaned up.

## How we work (agreed 2026-11-28)
- Per AC: short talk → developer builds step by step from the ticket → if stuck, researches, comes back → Claude checks → next.
  Developer chose this over the up-front design Q&A; `design.md` is written from what they learned. Don't make them feel judged for it.
- Chat: one step at a time; next step only after "done". Keep the tone warm.
- Before giving a build step, check it against the ticket's `design.md` (the dev-mode slip on 2026-11-29).
- Claude commits its own docs edits as separate `docs:` commits on the current branch (never code, never push).
- Docs go in the same PR as the ticket's code.

## Learned in chat (WAL-0.3)
- Healthcheck = exit code only (0 healthy). Retries = consecutive failures while running; a crash = `Exited`, no checks. `start_period` for slow apps.
- `$` = filled by Compose from `.env`; `$$` = filled inside the container from its own env vars.
- `CMD` vs `CMD-SHELL` (sh); `bash -c`; `sh` has no `/dev/tcp`.
- `; echo $?` makes a healthcheck always succeed. Developer pushed back, then proved it themselves with port 9999.
- Init scripts run only on an empty volume. Never `down -v` on real data.
- Inside Compose, `localhost` = same container; use the service name. Default network is created automatically.
- `depends_on` short form waits for "started" only; `condition: service_healthy` waits for the healthcheck.
- Each app chooses its default listen address (Postgres/Keycloak: all addresses; Vault dev: `127.0.0.1`).
