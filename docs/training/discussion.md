# Current discussion (2026-11-30)

## Now: WAL-0.4 Vault secrets + health groups (in progress)
Branch `feature/WAL-0.4-vault-secrets-health`, created from `main` @ `31921e6`.
Ticket: `docs/backlog/E0-platform/WAL-0-platform-skeleton/WAL-0.4-vault-secrets-health/ticket.md`.

### Done so far (by hand, to learn; the ticket wants it scripted later)
- `vault login` (root), `vault secrets list`: only built-in engines. `kv put` gave a misleading **403** (mount missing, not permissions):
  proved with `vault token lookup` → `[root]`. Enabled `vault secrets enable -path=secret kv-v2`. Learned versions (`version 3`), `kv get`,
  `kv metadata delete` (all versions) vs `kv delete` (latest only). UI exists at `http://localhost:8200`; CLI chosen because it can be scripted.
- **Decision: secret path `secret/thoupay-wallet`** with keys `spring.datasource.username` / `spring.datasource.password`
  (Spring Cloud Vault default = app name; keys map straight to properties). Developer first chose `secret/thoupay/datasource` ("group per topic"),
  then switched: convention over configuration, no extra Spring config, easy to remember. Values match `.env` (checked without printing).

- **App reads DB creds from Vault ✅ (committed `8d8ca0c`):** `spring-cloud-starter-vault-config` + Spring Cloud BOM `2026.0.0`;
  `spring.config.import: "optional:vault://"`, `spring.cloud.vault.uri: http://localhost:8200`. Tests: `systemProperty 'spring.cloud.vault.enabled', 'false'`
  on the Gradle `test` task (covers `ModularityTest`, which doesn't use `@FullContextTest`). Developer chose "Vault off in tests" (A); Claude added speed/focus/CI reasons.
  **Proved:** IntelliJ run config has no `SPRING_DATASOURCE_USERNAME/PASSWORD`, only URL + `SPRING_CLOUD_VAULT_TOKEN` (root, for now) → app starts.
  Mistakes met: first put `enabled: false` in **main** `application.yml` (build green for the wrong reason, "green ≠ correct"); `vault://` without `optional:`
  fails when Vault is disabled. Read the last `Caused by` + last stack line (it was `ModularityTest`, not the app).
  **Found on their own by debugging:** Spring Cloud Vault doesn't fail fast by default (sealed Vault → confusing DB error later); default URI scheme is `https`.
  Commit message says `feat`; WAL-0.3 rule was `chore` for infra/tooling. Fine either way, mention once.

- **AC 2 decided + proved (2026-11-30, not committed yet):** `spring.cloud.vault.fail-fast: true`, `optional:vault://` kept (needed for tests;
  `optional:` does NOT disable fail-fast when Vault is enabled). **No in-app retry**: first wanted 15 s (measured 5 s restart × 3, good reasoning), then saw a
  restarted Vault stays sealed; Spring Cloud Vault 5.1.0 has no `retry` properties at all (Claude checked the jar). Decision: fail fast, the platform
  restart policy retries (k8s backoff / compose `restart:`). Corrected their idea that the Vault healthcheck restarts the app (it doesn't).
  Proof: sealed → `503 ... "Vault is sealed"`, exit 1; stopped → `Connection refused localhost:8200`, exit 1. Both before Postgres.
  Mistakes met: stale build output (old yml without fail-fast) → "rebuild when config does nothing"; tried `-Dspring.config.import` in Gradle to
  override the yml (imports are additive, not overridden).
  Cleanup: `spring-retry` is now on the classpath (added while trying retry) → remove; `logging.level.org.springframework.vault.core.lifecycle: ERROR` → ask why.

  ✅ Committed by developer (spring-retry removed, build green).
- **Q3 app token done (2026-11-30, by hand, not committed yet):** policy `infra/compose/vault/thoupay-wallet.hcl` = read only on
  `secret/data/thoupay-wallet` (first put it inside server `config.hcl`, then `secret/thoupay-wallet` without `data/`; Vault's own error message
  gave the `data/` format). Uploaded via `docker exec -i <c> vault policy write thoupay-wallet - < file` (Git Bash; learned stdin pipe vs mount,
  shell resolves the path, `vault login` = `~/.vault-token` per client, "hotel keycard"). Token: `vault token create -policy=thoupay-wallet`
  → policies `default`+`thoupay-wallet`, **768h TTL, renewable** (expiry problem flagged, come back to it: renewal/AppRole). Spring read
  `secret/data/application` too → 403; developer chose to disable it: `spring.cloud.vault.kv.default-context: ""` (nit: redundant
  `kv.application-name` line). Proof: app started with the app token; write with app token → 403.

  ✅ Committed by developer.
- **Setup script in progress (2026-11-30, latest edits NOT committed):** `infra/compose/vault/vault-setup.sh` (sources `../.env`, uses
  `VAULT_ROOT_TOKEN` from git-ignored `.env`, container `thoupay-secret`). Has: idempotent `secrets enable` (`secrets list | grep -q "^secret/"`),
  `kv put` from `PG_USER`/`PG_PASSWORD`, `policy write` via stdin. Proved: 2 runs clean. Added `set -euo pipefail` (taught: `$?` = last command
  only; -e/-u/pipefail). Sealed run stops after the first exec ✅, but inside `sh -c` a failed `secrets list` is read as "not enabled" → tries
  `enable` (day-one 403 trap again). They needed the list of commands spelled out ("I don't get it" → gave the 4 commands).
  They ran it with `sh` instead of `bash` (reminded).

### Next step (start here)
1. **Open task given:** add a `vault status` check at the top of `vault-setup.sh` → exit with "Vault is sealed, run unseal.sh first"
   (status exit 2 = sealed, 1 = error/down). Test sealed + unsealed. Then add step 4: `vault token create -policy=thoupay-wallet`
   (how to hand the token to the app without printing it? ask). Test on a fresh, empty Vault once. Developer was tired at the end.
4. Health groups (AC 3): planted liveness flaw, let them decide first. 5. Testcontainers Vault test (AC 4). 6. ADR + runbook (sealed/empty Vault).
- `uri` is hard-coded to localhost: override by env in k8s later.

## WAL-0.3 ✅ merged 2026-11-29 (PR #14, `31921e6`, approved in 1 review round)
- Postgres `18.1-alpine` (+ DB `thoupay_auth` for Keycloak), Keycloak `26.8.2` (1G), Vault `2.2.2` (normal mode, raft at `/vault/file`, `disable_mlock`,
  manual init once, `infra/compose/vault/unseal.sh` run with `bash`). Ports on `127.0.0.1`, `PG_PORT` optional. Runbook: `docs/runbooks/local-platform.md`.
- Pushbacks accepted: empty profiles dropped; AC 1 = Vault healthy after `up -d` + documented init/unseal. Ticket updated.
- Review: `WAL-0.3-compose-core/review.md`. Optional follow-ups left: `PG_PORT` comment in `.env.example`, healthcheck `timeout`s,
  Postgres 18 mount path `/var/lib/postgresql`, final newlines, restart policy (decide for k8s).
- `design.md` files are git-ignored on purpose (local only).

### Carried to later tickets
- WAL-0.5: Keycloak gets its own Postgres user `keycloak` owning only `thoupay_auth` (added to its scope).
  WAL-0.5 ticket/design Q1 say `localhost:8080` for Keycloak; it's `8000` now. Fix the wording then.
- Heap drill seed: Keycloak grew from 499 to 625 MiB when its limit went 512M → 1G (JVM sizes heap from the container limit). Don't explain before the drill.
- `.env` has `PG_PORT=5433` (asked twice, no answer). Check the app URL matches if the DB seems unreachable.
- AC 3 test PR #12 comment in `BackendApplication` on `main`: remove in a later code PR.
- Old stopped containers (`thoupaydb`, random names) can be cleaned up.
- `gh` CLI is not installed: read PRs via the public GitHub API (PowerShell `Invoke-RestMethod`).

## How we work
- Per AC: short talk → developer builds step by step → if stuck, researches → Claude checks → next. `design.md` is written from what was learned.
- Chat: answer first, then ONE action (one edit or one command). Numbered sub-parts count as a list: don't. Next step only after "done". Warm tone.
- Ask for proof ("what did you test?") when they say "it works". Each fix: a concrete check they run themselves.
- Hands-on experiments make things click (`docker exec` tests, seeing the socket file, commenting out the key).
- Analogies that worked: Java (image = class), house (network = hallway, port = window; `127.0.0.1` = window into your own room),
  phone (unseal = PIN), desk + filing cabinet (RAM vs swap, mlock), restaurant back vs front door (socket vs TCP).
  Too abstract: Raft voting, VM tables. When they say "I don't get it" twice, cut the explanation to 2–3 lines.
- Before giving a build step, check it against the ticket's `design.md`.
- Claude commits its own docs edits as separate `docs:` commits (never code, never push). Docs ride in the ticket's PR.

## Learned in chat (WAL-0.3)
- Healthcheck = exit code only, runs inside the container like `docker exec`. `CMD` = you split words; `CMD-SHELL` = `sh -c` splits. `bash -c` = run this text.
- Quotes glue words into one item; `executable file not found in $PATH`. `echo $?` = exit code. `vault status`: 0 unsealed, 2 sealed, 1 error.
- `$` filled by Compose from `.env`; `$$` filled inside the container. Init scripts run only on an empty volume.
- Inside Compose, `localhost` = the container itself; use the service name. `depends_on` + `service_healthy`.
- Bind mount ("use my file", `:ro`) vs named volume ("Docker, keep this for me"). `up -d` recreates only changed containers.
- Vault: HCL, 8200 clients vs 8201 Vault-to-Vault, image default = dev mode, mlock/swap, `VAULT_ADDR`, init once / unseal every start.
- Memory: over the limit = OOMKilled (137); restart alone = crash loop; limit from peak + headroom.
- bash: `source` needs a path with `/` under `sh`; `$(dirname "$0")`; `${VAR:?msg}`; shebang ignored when run as `sh file`; `-it` only for typing.
- `.gitignore`: `git check-ignore --no-index -v` shows the truth even for tracked files.
