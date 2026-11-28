# Current discussion (2026-11-29)

## Now: WAL-0.3 Docker Compose `core` profile (in progress)
Branch `feature/WAL-0.3-compose-core`. File: `infra/compose/docker-compose.yaml`.

### Done
- **Postgres** (committed `12fbf33`): `postgres:18.1-alpine`, profile `core`, 512M limit, named volume `pgdata`,
  credentials from ignored `.env` + committed `.env.example`, healthcheck `pg_isready -U $${POSTGRES_USER} -d $${POSTGRES_DB}`.
  Proved: healthy; `down`/`up` keeps a test table, `down -v` removes it (AC 3 behaviour, runbook still to write). Uses ~60 MB.
- **Keycloak** (NOT committed yet): `keycloak/keycloak:26.8.2`, `start-dev`, port `8000:8080`, 512M limit,
  bootstrap admin from `.env`, `KC_HEALTH_ENABLED`, bash `/dev/tcp` healthcheck on port 9000 (no curl in the image).
  Proved the check can fail (port 9999 → unhealthy, back to 9000 → healthy).
  Stores data in database `thoupay_auth` on the same Postgres (created by init script `db/init/01-create-auth-database.sql`). Tables verified.
- **Decision (for design.md):** Keycloak DB = separate database on the same Postgres. Reasons: saves memory (AC 4 budget 2 GB);
  if Postgres is down the wallet is down anyway. Production would often separate them.

### Next step (when the developer is back)
1. `depends_on` with `condition: service_healthy` for Keycloak, then commit the Keycloak work.
2. Vault (same pattern: pin, profile, limit, healthcheck, volume if needed).
3. `observability` / `messaging` placeholders, AC 1 clean-clone test (< 3 min), AC 2 app + Flyway against compose Postgres,
   AC 4 `docker stats` total < 2 GB, runbook section, then write `design.md` from what was learned (edge cases: app on host vs compose, port in use).

### Small leftovers
- Port `5432` is fixed again (developer removed `${PG_PORT:-5432}`); revisit with the "port in use" edge case.
- AC 3 test PR #12 comment in `BackendApplication` on `main`: remove in a later code PR.
- Old stopped containers (`thoupaydb`, random names) can be cleaned up.

## How we work (agreed 2026-11-28)
- Per AC: short talk → developer builds step by step from the ticket → if stuck, researches, comes back → Claude checks → next.
  Developer chose this over the up-front design Q&A; `design.md` is written from what they learned. Don't make them feel judged for it.
- Chat: one step at a time; next step only after "done". Keep the tone warm (they asked "are you angry?" when replies felt dry).
- Claude commits its own docs edits as separate `docs:` commits on the current branch (never code, never push).
- Docs go in the same PR as the ticket's code.

## Learned in chat (WAL-0.3)
- Healthcheck = exit code only (0 healthy). Retries = consecutive failures while running; a crash = `Exited`, no checks. `start_period` for slow apps.
- `$` = filled by Compose from `.env`; `$$` = filled inside the container from its own env vars.
- `CMD` vs `CMD-SHELL` (sh); `bash -c`; `sh` has no `/dev/tcp`.
- `; echo $?` makes a healthcheck always succeed. Developer pushed back, then proved it themselves with port 9999. Good lesson: a check that can't fail proves nothing.
- Init scripts run only on an empty volume. Never `down -v` on real data; later changes go through Flyway / Keycloak / infra tooling.
- Inside Compose, `localhost` = same container; use the service name. Default network is created automatically.
