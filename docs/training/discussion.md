# Current discussion (2026-12-03)

## Now: WAL-0.4 ✅ merged, WAL-0.5 next
WAL-0.4 squash-merged 2026-12-03 as `a11f0ee feat(WAL-0.4): Vault secrets + health groups. (#17)`, approved in 1 review round.
Next: WAL-0.5 (Keycloak). Start with the chat overview (what we do / what to prepare / what to learn), then build step by step.
Story target for all of WAL-0: Sun 2026-12-06 (WAL-0.5, 0.6, 0.7 left, so it will slip: talk about it honestly at WAL-0.5 start).

## WAL-0.4 summary (review: `WAL-0.4-vault-secrets-health/review.md`)
- Secret `secret/thoupay-wallet` (KV v2), Spring Cloud Vault `optional:vault://`, `fail-fast: true`, no in-app retry (platform restarts).
- App token with read-only policy `thoupay-wallet`, created by `infra/compose/vault/vault-setup.sh` into git-ignored `infra/compose/.env.app`.
- Health: liveness = `livenessState`; readiness = `readinessState` + `db`. Hikari `connection-timeout: 5000`. Vault memory 384M.
- **2026-12-03: `vault` removed from readiness.** Developer first said "keep it, fix Vault asap", then reasoned it out: no request uses Vault after
  startup → a Vault outage would block all traffic → the on-call engineer should get an alert, not the users. Their PR Decision:
  "Vault not in readiness: unused after startup, would block traffic, alert on-call (Vault alert = follow-up, Prometheus)".
  Asked how on-call gets alerted → explained Prometheus rule → Alertmanager/Grafana → phone/Slack.
  Proved: Vault stopped while app runs → readiness UP.
- Removed the test flag `validate-group-membership=false` (only existed because of `vault` in readiness). They first gave the wrong reason
  (static/config timing); corrected: Vault off in tests → no `vault` indicator → group validation fails.
- `VaultSecretIntegrationTest` now uses `vault-user`/`vault-pass` (not `test`, the Postgres container default); proved red with a wrong value.
- Mistakes today: forgot to rebuild (config did nothing, 2nd time); IntelliJ Gradle `build` button ≠ `clean build` (7 up-to-date) →
  read "N executed / up-to-date" in the output. Said "build successful" without pasting: asking for the last lines caught it again.
- Follow-ups left in review.md: fail-fast test, `show-components` exposure, k8s probe timeouts, `SPRING_CLOUD_VAULT_URI` in k8s, token renewal/AppRole,
  `kv put` new version each run, pass secrets by name in `vault-setup.sh`, test method rename `readsDbCredentialsFromVault`, duplicate actuator dep,
  `System.setProperty` leak comment, Vault alert (Prometheus). Runbook rows written by Claude: developer still to read them.

## Carried to later tickets
- WAL-0.5: Keycloak gets its own Postgres user `keycloak` owning only `thoupay_auth` (added to its scope).
  WAL-0.5 ticket/design Q1 say `localhost:8080` for Keycloak; it's `8000` now. Fix the wording then.
- Heap drill seed: Keycloak grew from 499 to 625 MiB when its limit went 512M → 1G (JVM sizes heap from the container limit). Don't explain before the drill.
- Hikari still to learn part time: maxLifetime, leak detection, pool sizing, exhaustion drill (good incident candidate). Use their pen-cup analogy.
- `.env` has `PG_PORT=5433` (asked twice, no answer). Check the app URL matches if the DB seems unreachable.
- AC 3 test PR #12 comment in `BackendApplication` on `main`: remove in a later code PR.
- Old stopped containers (`thoupaydb`, random names) can be cleaned up.
- `gh` CLI is not installed: read PRs via the public GitHub API (PowerShell `Invoke-RestMethod`).

## How we work
- Per AC: short talk → developer builds step by step → if stuck, researches → Claude checks → next. `design.md` is written from what was learned.
- Chat: answer first, then ONE action (one edit or one command). Numbered sub-parts count as a list: don't. Next step only after "done". Warm tone.
- Ask for proof ("paste the last lines") when they say "it works" / "build successful". Each fix: a concrete check they run themselves.
- A new test must be seen red once (break the input, not the assertion).
- Hands-on experiments make things click. When a concept is unclear, explain it in 2–3 lines with the concrete failure ("2 AM, Vault down → users blocked").
- Analogies that worked: Java (image = class), house (network = hallway, port = window), phone (unseal = PIN), desk + filing cabinet (RAM vs swap),
  restaurant back vs front door (socket vs TCP), pen cup (Hikari), glass of water (memory headroom), hotel keycard (vault login).
  Too abstract: Raft voting, VM tables. When they say "I don't get it" twice, cut the explanation to 2–3 lines.
- Claude commits its own docs edits as separate `docs:` commits (never code, never push). Docs ride in the ticket's PR.

## Learned in chat
- WAL-0.3: healthcheck = exit code; `CMD` vs `CMD-SHELL`; `$` vs `$$` in Compose; service name not `localhost`; bind mount vs named volume;
  Vault init once / unseal every start; OOMKilled (137); bash `source`, `$(dirname "$0")`, `${VAR:?msg}`; `git check-ignore --no-index -v`.
- WAL-0.4: KV v2 paths (`secret/data/...` in policies); fail-fast; config loaded before beans (static Testcontainers); context cache key;
  liveness vs readiness (readiness = only what every request needs); health group validation; Hikari basics; peak + headroom.
