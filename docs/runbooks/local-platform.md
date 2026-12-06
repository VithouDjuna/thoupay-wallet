# Runbook: local platform and CI

> A runbook is a short "what to do when X happens" note. Follow the steps in order.

---

## CI is red but the build works on my laptop

**What it means:** CI found a difference between your laptop and a clean Linux machine. CI is usually right.
Don't rerun until it's green, and don't change CI to look like your laptop. Find the difference and fix the cause.

### Steps
1. **Find the failing step.** On GitHub, open the PR → **Checks** → `wallet_backend` → the red job → the red step.
   Read the first error line, not the last one.
2. **If tests failed, download the test report.** On the run page, scroll down to **Artifacts** → `test-reports`
   (kept for 7 days). Open `build/reports/tests/test/index.html` in a browser.
3. **Run the same command as CI, from a clean state:**
   ```bash
   cd backend
   ./gradlew clean build --no-daemon
   ```
   Use a new terminal **without** your local env vars (CI has none). If it's red now, fix it locally.
4. **Still green locally? Check the usual causes:**

| Error you see in CI | Cause | Fix |
|---|---|---|
| `./gradlew: Permission denied` | Git stored `gradlew` as not executable (Windows has no such flag) | `git update-index --chmod=+x backend/gradlew`, then commit |
| `/bin/sh^M: bad interpreter` | A script has Windows line endings | Add `*.sh text eol=lf` and `gradlew text eol=lf` to `.gitattributes` |
| `Connection refused` to the DB / a service | Tests used your local DB through `SPRING_DATASOURCE_*` env vars | Tests must use Testcontainers (`@FullContextTest`), never local services |
| `FileNotFoundException` / class not found | Upper/lower case in a file name (`Application.YML` vs `application.yml`) | Rename with `git mv` to the exact case |
| A date or time test fails | The runner uses UTC, your laptop uses Asia/Bangkok | Use a fixed `Clock` in tests |
| A test fails only sometimes | Timing (`Thread.sleep`) or test order | Wait for a condition, not a time; make each test clean up its own data |
| Library not found | Your `~/.gradle` has an old copy, the runner doesn't | Declare the dependency in `build.gradle` |
| Job stopped at 15 min | `timeout-minutes: 15` was hit (a hung test or container) | Find the stuck test in the log; don't raise the timeout first |

5. **Fix, push, and check that CI goes green.** Write one line in the PR about what the difference was.

### `main` is red but every PR was green
Each PR was tested against the old `main`. The ruleset turns on "branches must be up to date" to prevent this.
If it still happens: fix forward with a new PR right away. Nobody merges anything else until `main` is green.

---

## Branch protection on `main` (set by hand in GitHub)

These settings live in GitHub, not in the code, so they are written down here.
Source of truth: [protect-main.json](protect-main.json) (exported ruleset).
Where: GitHub → **Settings** → **Rules** → **Rulesets** → `protect-main`.

| Rule | Setting | Why |
|---|---|---|
| Target | default branch (`main`) | |
| Require a pull request | on, 0 approvals (solo project) | No direct pushes to `main` |
| Merge method | **squash only** | One clean commit per PR on `main` |
| Required status check | `verify` | The one check that sums up all jobs (`alls-green`). A skipped `backend` job counts as OK (frontend-only PR) |
| Branches must be up to date | on | Prevents "every PR green, `main` red" |
| Block force pushes | on | History on `main` can't be rewritten |
| Block deletion | on | `main` can't be deleted |
| Bypass list | empty | Nobody, including the owner, skips the rules |

### If you change a rule
1. Change it in GitHub.
2. Export it again: Rulesets → `protect-main` → **⋯** → **Export ruleset**.
3. Replace `docs/runbooks/protect-main.json` with the export and commit it.

---

## Docker Compose: start, stop and reset

Run every command from `infra/compose`. The `core` profile starts PostgreSQL (`thoupay-db`), Keycloak (`thoupay-auth`)
and Vault (`thoupay-secret`).

### First time on a new machine
1. Copy `.env.example` to `.env` and fill in the values (`.env` is ignored by Git, never commit it).
2. Start everything:
   ```bash
   docker compose --profile core up -d
   ```
   Postgres and Keycloak become `healthy` in about 1 minute. Vault stays `unhealthy`: it is new and sealed.
3. Set up Vault **once** (the key and token are shown only once, copy them right away):
   ```bash
   docker exec thoupay-secret vault operator init
   ```
   This makes 5 unseal keys; any 3 of them unlock Vault. Put 3 of them in `.env` as `VAULT_UNSEAL_KEY_FIRST`, `_SECOND`, `_THIRD`
   and `Initial Root Token` as `VAULT_ROOT_TOKEN`. Keep the other 2 keys somewhere safe outside the repo.
4. Unseal Vault (Git Bash, from anywhere):
   ```bash
   bash infra/compose/vault/unseal.sh
   ```
5. Check: `docker ps` shows all 3 as `healthy`.

### Daily use
| Command | What happens | Data |
|---|---|---|
| `docker compose --profile core up -d` | Starts the containers. After a file change, recreates only the changed ones | Kept |
| `docker compose --profile core down` | Stops and removes the containers | **Kept** (in the volumes `pgdata`, `vaultdata`) |
| `docker compose --profile core down -v` | Stops, removes the containers **and the volumes** | **Deleted**: tables, Keycloak users, Vault secrets |

- After every start or restart, Vault is sealed again: run `bash infra/compose/vault/unseal.sh`.
- After `down -v`, your Vault key and token in `.env` are dead. Do "First time" steps 3 and 4 again.
- Never run `down -v` on data you want to keep.

### See what a container is doing
| Need | Command |
|---|---|
| Status of all containers | `docker ps` |
| Logs of one container (live) | `docker logs -f thoupay-auth` |
| Why a container is `unhealthy` | `docker inspect --format "{{json .State.Health}}" thoupay-secret` (last 5 checks, exit code + output) |
| Memory use | `docker stats --no-stream` |
| Vault state | `docker exec thoupay-secret vault status` (`Sealed true` = run the unseal script) |
| Run SQL | `docker exec thoupay-db psql -U <PG_USER> -d thoupay -c "select 1;"` |

### Usual failures
| What you see | Cause | Fix |
|---|---|---|
| `thoupay-secret` `unhealthy` after a restart | Vault is sealed (normal after every start) | `bash infra/compose/vault/unseal.sh` |
| Unseal fails with an invalid key | Volume was reset (`down -v`), the key in `.env` is from the old Vault | Init again ("First time" steps 3 and 4) |
| Unseal script: `source: not found` or `.env: file not found` | Started with `sh` (no `source` on Ubuntu) or an old script version | Run it with `bash`; the `source` line must be `source "$(dirname "$0")/../.env"` |
| Unseal script: `missing unseal key first/second/third in .env` | That key line in `.env` is empty or commented out | Fill in `VAULT_UNSEAL_KEY_FIRST/SECOND/THIRD` (3 different keys from the first init) |
| Vault log: `open /vault/data/node-id: permission denied` | Volume mounted on a folder owned by `root` | Mount and raft `path` must both be `/vault/file` |
| A container shows `Exited (137)` | OOMKilled: it went over its memory limit | `docker stats --no-stream`; raise the limit from peak use + headroom, not from one idle snapshot |
| `port is already allocated` on `up` | Another program or old container uses 5432, 8000 or 8200 | `docker ps -a` and stop the old container (for example `thoupaydb`), or stop the local program. For Postgres you can also set `PG_PORT=5433` in `.env`, then change `SPRING_DATASOURCE_URL` to `localhost:5433` too |
| App won't start: `Status 503 ... Vault is sealed` | Vault restarted and is sealed again. The app fails fast on purpose (no in-app retry) | `bash infra/compose/vault/unseal.sh`, then start the app again |
| App won't start: `Connection refused ... localhost:8200` | The Vault container is not running | `docker compose --profile core up -d`, unseal, then start the app again |
| App won't start: `403 ... permission denied` from Vault | The token in `infra/compose/.env.app` belongs to an old Vault (after `down -v` and a new init) or was never created | `bash infra/compose/vault/vault-setup.sh` (writes the secret, the policy and a new token to `.env.app`), make sure the run config loads `.env.app`, start the app again |
| Vault is fine, but the DB login fails (`password authentication failed` or no password) | Vault is empty: `secret/thoupay-wallet` is missing or old. A missing secret is not an error for Spring, it just gets no credentials | `bash infra/compose/vault/vault-setup.sh` (copies the values from `.env` into Vault). Check: `docker exec thoupay-secret vault kv get secret/thoupay-wallet` (needs a login) |
| Keycloak crashes: `permission denied for table databasechangelog` | Your `pgdata` volume is older than WAL-0.5: Keycloak's tables belong to `admin`, not `AUTH_DB_USER`. Init scripts in `db/init` run only on an **empty** volume | Easy: reset only Postgres: `docker compose --profile core down`, `docker volume rm compose_pgdata` (if it's "in use": `docker rm thoupay-db` first), `up -d`. Loses the tables and Keycloak data, Vault is untouched. Keep data: as `PG_USER` in `thoupay_auth`, give every table to the new user (`ALTER TABLE ... OWNER TO <AUTH_DB_USER>`, generated with `SELECT format(...)` over `pg_tables`). Don't use `REASSIGN OWNED BY admin` (it moves the database ownership too) |
| App starts but `flyway_schema_history` is missing in `thoupay` | The app's URL points at another database (for example `/postgres`) | `SPRING_DATASOURCE_URL` must end with `/thoupay` (see `backend/.env.example`) |

## Keycloak realm `thoupay` (WAL-0.5)

**LOCAL ONLY.** Production never imports this realm.

- Admin console: http://localhost:8000 (login: `KC_USER` / `KC_PASSWORD` from `infra/compose/.env`).
- The realm comes from `infra/compose/keycloak/import/thoupay-realm.json`. Keycloak imports it on start **only if `thoupay` doesn't exist yet**
  (so after a fresh volume it comes back by itself; on an existing one the log says `Realm 'thoupay' already exists. Import skipped`).
- Changed something in the admin UI? Run `bash infra/compose/keycloak/export-realm.sh`, then commit the JSON. The script removes keys and secrets,
  and fails if any are left.

### Test users (throwaway passwords)

| Username | Role | Password |
|---|---|---|
| `customer` | CUSTOMER | `customer-local` |
| `merchant` | MERCHANT | `merchant-local` |
| `ops-admin` | OPS_ADMIN | `ops-admin-local` |
| `finance-admin` | FINANCE_ADMIN | `finance-admin-local` |
| `auditor` | AUDITOR | `auditor-local` |
| `no-role` | (none) | `no-role-local` |

Every user also has `<username>@thoupay.local`, a first name and the last name `Test`. Keycloak 26 asks for these at the first login
("Verify profile") if they're missing.

| What you see | Cause | Fix |
|---|---|---|
| Login in the web app stops at "Update account information" | A new user has no email, first name or last name | Fill them in (Users → user → Details), then run `export-realm.sh` |
| Login error `Missing parameter: code_challenge_method` | The client forces PKCE (S256) and the app didn't send a challenge | Expected for anything not using PKCE. The web apps send it through `oidc-client-ts` |
| Login error `Invalid parameter: redirect_uri` | The app's URL isn't in the client's "Valid redirect URIs" | Customer app = `http://localhost:5173/*`, admin app = `http://localhost:5174/*` |
| Fresh volume, but realm `thoupay` is missing | The import folder wasn't mounted (empty folder) | `docker exec thoupay-auth ls /opt/keycloak/data/import` must show `thoupay-realm.json`. Run compose from `infra/compose` |
| "Log out" in a web app ends on a Keycloak error page | The client has no "Valid post logout redirect URIs" | Set it to `+` (= same as the redirect URIs), then `export-realm.sh` |

### Get a token from the command line

Our clients have no password grant ("Direct access grants" is off on purpose), so `curl -d grant_type=password` won't work.
The script does the same PKCE login as the web apps and prints only the access token:

```bash
TOKEN=$(bash infra/compose/keycloak/get-token.sh customer customer-local)
curl -i -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/me
```

- `get-token.sh <user> <password>` → customer app client (`thoupay-customer-web`, origin `http://localhost:5173`)
- Admin app client: add `thoupay-admin-web http://localhost:5174` after the password
- `curl -i` → also print the status line and headers (you want to see `401` and `WWW-Authenticate` when it fails)
- See what's inside a token: paste it into https://jwt.io only for **local** tokens, never a real one. Offline:
  `echo "$TOKEN" | cut -d. -f2 | tr '_-' '/+' | base64 -d 2>/dev/null`
  (`cut -d. -f2` = the middle part (claims), `tr` = base64url → base64; a missing `}` at the end is only missing padding)
- The token lives 5 minutes. After that, run the script again.

### API answers 401: usual causes

The 401 body always says the same thing on purpose. The real reason is in the API log at DEBUG (`AuthProblemDetailHandler`,
"Authentication failed: …"), and for a bad token also in the `WWW-Authenticate` response header (`error_description="…"`).
With no token at all, the header has no reason, only `Bearer`.

| Reason in the log / header | Cause | Fix |
|---|---|---|
| `Full authentication is required` | No `Authorization` header (or not `Bearer <token>`) | Send `Authorization: Bearer $TOKEN`. In the web apps: logged out, or the session tab was closed (tokens are in sessionStorage) |
| `Jwt expired at …` | Token older than 5 minutes (+ 60 s clock grace) | Get a new token. If it happens with a fresh token, the clocks differ: compare `date -u` on the host with `docker exec thoupay-auth date -u` |
| `The iss claim is not valid` | The token's `iss` isn't `AUTH_ISSUER_URI` (default `http://localhost:8000/realms/thoupay`). Usually: token from another realm, or Keycloak reached by another name (`127.0.0.1`, `keycloak:8080`) when the token was made | Get the token through `localhost:8000`. Keycloak's `KC_HOSTNAME` pins the name; the API's `AUTH_ISSUER_URI` must be the same string |
| `Signed JWT rejected: Invalid signature` | The token was changed, or cut off when copying (a missing last character is enough) | Copy the whole token again (`echo ${#TOKEN}` shows its length) |
| `Signed JWT rejected: Another algorithm expected, or no matching key(s) found` | The token was signed by a key the API doesn't know: other Keycloak, or the realm was re-created (new keys) and the API still has old keys | Get a new token. Still failing after a realm reset → restart the API (it caches the JWK set) |
| `Couldn't retrieve remote JWK set` / connection refused | The API can't reach Keycloak at `AUTH_JWK_SET_URI` | Keycloak running? `curl http://localhost:8000/realms/thoupay/protocol/openid-connect/certs`. In Docker the API needs the internal name (`http://keycloak:8080/...`), not `localhost` |
| Browser shows "Cannot reach the API" (no 401 at all) | Not a 401: CORS blocked the call, or the API is down | Browser console says "blocked by CORS policy" → the app's origin must be in `APP_CORS_ALLOWED_ORIGINS` (default 5173, 5174) |

A **403** (not 401) means the token is fine but the role is missing (for example `CUSTOMER` on `/api/v1/admin/**`). Check the roles with `/api/v1/me`.

## Web apps (frontend)

Two React apps in `frontend/` (npm workspaces). Details: `docs/backlog/E0-platform/WAL-0-platform-skeleton/WAL-0.5-keycloak-auth/frontend.md`.

```bash
cd frontend
npm install            # first time, or after package.json changed
npm run dev:customer   # http://localhost:5173  (thoupay-customer-web)
npm run dev:admin      # http://localhost:5174  (thoupay-admin-web)
npm run gen:api        # API running on 8080 → regenerate the TypeScript types from /v3/api-docs
```

| What you see | Cause | Fix |
|---|---|---|
| `Port 5173 is already in use` and Vite stops | `strictPort` is on: Keycloak and CORS only accept 5173/5174, so another port would fail later anyway | Stop the other process on that port |
| TypeScript errors after a backend change | The API contract changed and `schema.d.ts` is old (or new) | `npm run gen:api`, then fix what the compiler shows. That's the point: contract changes break the build, not the user |
