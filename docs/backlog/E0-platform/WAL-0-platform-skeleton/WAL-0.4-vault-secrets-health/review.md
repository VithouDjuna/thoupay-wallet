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

**Nits (AC 1)**
- [ ] `vault-setup.sh:24`: each run adds a new KV version, and `:27` creates a new 768h token without revoking the old one (already in follow-ups, the AppRole/renewal talk).

### AC 2: Vault stopped or sealed → behaviour matches the decision, log says why: ✅ passes

**Good**
- Decided with evidence: measured the restart time first, then dropped the retry idea after seeing that a restarted Vault stays sealed.
- Proved both cases by hand: sealed → `503 ... Vault is sealed`, exit 1; stopped → `Connection refused localhost:8200`, exit 1, both before Postgres.
- `kv.default-context: ""` removes the 403 on `secret/application` with a read-only token. Correct fix, not a wider policy.

**Also missing (follow-up, not blocking)**
- [ ] AC 2 is proved only by hand. If someone deletes `fail-fast: true` later, every test stays green. → Do: one test with Vault enabled and a wrong `uri` (for example `http://localhost:1`) that expects the context to fail to start. ✔ Proof: remove `fail-fast` → that test goes red.

**Nits**
- [ ] `application.yml:19`: `uri: http://localhost:8200` is fine locally. In k8s set `SPRING_CLOUD_VAULT_URI` as an env var (it overrides the yml); no code change needed. Note for WAL-0.6.
- [ ] `application.yml`: no newline at the end of the file.

### AC 3: liveness and readiness groups match the decision: ✅ passes

**Good**
- Pushed back on the planted Ops requirement with a real argument (dependency outage → every pod restarts → crash loop). Ops agreed, ticket updated.
- Found the 30 s Hikari wait on your own, reasoned it to thread exhaustion and liveness failing anyway, measured 5 s after the change.
- Proved both ways: Postgres stopped → readiness DOWN, liveness UP; Postgres back → readiness UP without a restart.

**Should fix (discuss first)**
- [x] (2026-12-03: developer first wanted to keep it ("fix Vault asap"), then reasoned that a Vault outage should reach the on-call engineer through an alert, not users. `vault` removed (`499e57f`). Proved: Vault stopped while the app runs → readiness `UP` with `db` + `readinessState` only. Vault alert = follow-up with Prometheus.) `application.yml` readiness `include: vault`: the app reads Vault **once at startup** and never again. If Vault goes down later, every pod turns unready and all traffic stops, although the app still has its DB credentials and works. → Do: decide whether `vault` belongs in readiness; write the reason as a PR Decision. ✔ Proof: Vault stopped while the app runs → readiness stays UP and an API call still works.

**Also missing (follow-up, WAL-0.6 k8s)**
- [ ] `show-components: always` on a public `/actuator/health` tells anyone that you use Postgres and Vault and whether they are up. → Do: `when-authorized`, or a separate management port that only the cluster can reach. ✔ Proof: anonymous `curl /actuator/health` shows only `status`.
- [ ] The `management.endpoints.web.exposure` block was removed, so `info` is no longer exposed. Fine if on purpose, say so in the PR.
- [ ] With the DB down, readiness takes ~5 s (Hikari timeout), but a k8s probe's default `timeoutSeconds` is 1 s. Pick probe timeouts in WAL-0.6 knowing this.

### AC 4: integration test reads the secret from Vault: ✅ passes

**Good**
- A real Vault (Testcontainers, same `2.2.2` image as compose) with the real secret path, so the test proves the wiring, not a mock.
- Worked out why Vault has to start in `static {}` (config is loaded before any bean exists), and why `@TestPropertySource` creates a second cached context.
- Read the XML reports after the "no errors" mix-up, and kept the other tests fast with Vault off.

**Should fix**
- [x] (2026-12-03: removed. Proof took 3 tries: IntelliJ's Gradle `build` button ran without `clean` (7 up-to-date); terminal `./gradlew clean build` → 8 executed, green.) `build.gradle:30`: `validate-group-membership=false` was only needed because `vault` was in readiness. Now that it's out (`499e57f`), the flag only hides mistakes: a typo in a group member (like `liveliness`) would pass every test. → Do: remove the line. ✔ Proof: `./gradlew clean build` green without it.
- [x] (2026-12-03, `35475af`: `vault-user`/`vault-pass`. Proved green, then `vault-user-x` in Vault only → red `expected "vault-user" but was "vault-user-x"`, reverted.) `VaultSecretIntegrationTest:22-23`: `test`/`test` is also the Testcontainers Postgres default, so the value doesn't prove where it came from. → Do: use values only Vault has (for example `vault-user` / `vault-pass`). ✔ Proof: test green; change the value in `withInitCommand` only → test red.

**Nits**
- [ ] `VaultSecretIntegrationTest:36`: name says username, test checks password too → `readsDbCredentialsFromVault`.
- [ ] `VaultSecretIntegrationTest:28-29`: `System.setProperty` stays set for every later test in the same JVM. Harmless while Vault is off elsewhere; worth one comment line.
- [ ] `build.gradle:40,68`: `spring-boot-starter-actuator` declared twice.

## Round 1 verdict (2026-12-03): ✅ approved
All 4 ACs proved, build green, Decisions in the PR are the developer's own (readiness line written today in their words).
Open nits and "Also missing" items are follow-ups, not blockers. Squash as `feat(WAL-0.4): Vault secrets + health groups`
(this also fixes the `ce5b7d7` message).
