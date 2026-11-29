# Current discussion (2026-11-29)

## Now: WAL-0.4 Vault secrets + health groups (not started)
Branch `feature/WAL-0.4-vault-secrets-health`, created from `main` @ `31921e6`.
Ticket: `docs/backlog/E0-platform/WAL-0-platform-skeleton/WAL-0.4-vault-secrets-health/ticket.md`.

### Next step
1. Start of ticket: answer in chat what we do / what to prepare / what to learn (no prep.md). Still to learn: Spring Cloud Vault and
   how the app gets its Vault token. Root token is in `infra/compose/.env` (`VAULT_ROOT_TOKEN`).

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
