# Current discussion (2026-12-06)

## 2026-12-06 end of day (read first): WAL-0.5 ✅ DONE
- Frontend merged unreviewed by the developer's choice (PR #19 `d5a8258`); Claude's 4 later docs commits went in via PR #20 (`fd05fbb`).
  `main` = everything. Review of Claude's frontend is still owed (points in the section below), not a blocker.
- Also today: `docs/learning/keycloak-and-vault/frontend-auth-for-tech-leads.md` (developer asked how to lead a frontend team on auth
  without coding it); **all 13 diagrams rewritten in plain tech terms, no metaphors** (developer's request), login-pkce split into 3 pages
  (was cut at 4096 px), URLs escaped `http:~//`, diagrams match the merged code, `test-card-printer` → `test-token-signing`.
- Developer prefers explanations as short bullets under bold headings (memory updated).
- Branch for notes now: `feature/WAL-0.6-logging-elk` (from `fd05fbb`, no upstream; push with `git push -u origin feature/WAL-0.6-logging-elk`).
- **Next (start here):** WAL-0.6 logging (ELK): in chat say what we do / what to prepare / what to learn (no prep.md), then design chat.
  Still open: ask about the `customer` password (≠ `customer-local`) and their stashed `KeycloakJwtAuthenticationConverter.java` change;
  4 API issues from `WAL-0.5-keycloak-auth/frontend.md` go into the next backend PR touching `identity`; follow-ups in WAL-0.5 `review.md`
  (`exp` required, `aud` check, traceId in 401/403 → WAL-0.6, Keycloak alert, gitleaks).

## 2026-12-06 late: PR #18 ✅ merged `61c7d64`, approved round 2
- Round 2: code approved; PR body fixed after review (title, AC 1 test names, `## Decisions`). Coached: AC 3 Decision lacks the cost,
  issuer Decision names the problem not the choice. Developer needed the roles allow-list explained very simply ("keep only our 5 roles").
- Claude's 3 docs commits weren't in the developer's push → not in the squash; cherry-picked onto `feature/WAL-0.5-frontend`.
- Developer asked "Keycloak UI or Keycloakify?" → **D35** (Keycloak hosted login page, Keycloakify maybe before Phase 9, never an in-app form).
- Claude's frontend done on `feature/WAL-0.5-frontend` (`904d596` code, `0c681be` docs): workspaces customer-web/admin-web/shared,
  oidc-client-ts PKCE, generated API types, `frontend-ci.yml`, `get-token.sh`, runbook (tokens, 401 causes, web apps), `frontend.md` with
  4 API issues (`*/*` content type, optional fields, 401/403 undocumented, `MeRecord` name). Post-logout redirect `+` on both web clients.
  Developer clicked through both apps: login + logout work.
- Open: developer's `customer` password ≠ `customer-local` (ask); their uncommitted `KeycloakJwtAuthenticationConverter.java` edit sits on this branch.
- PR #19 open (`4cdb22f`, developer squashed Claude's commits into one, content identical), body pasted, CI green.
  First push went to `main` (Claude's branch tracked `origin/main`) → blocked by branch protection; upstream unset, memory saved.
  Developer **postponed reviewing PR #19** ("when I'm available I'll check it and ask"). Don't merge unreviewed; when they come back,
  suggested review points: sessionStorage vs D32, admin role check = UI hint, `get-token.sh` secrets/cookie cleanup, agree/push back on 4 API issues.
- **Next (start here):** ask if they want to review PR #19 now; merge closes WAL-0.5.
  Then WAL-0.6 logging (ELK). API issues from `frontend.md` go into the next backend PR touching `identity`.

## 2026-12-06 evening: WAL-0.5 fixes for code review round 1, pushed
- PR #18 head now `24cab07` (pushed, in sync). Done since round 1 (`aab3de9`): AC 2 (`79a6367`), CORS 5173/5174 + public path test +
  wrong-issuer test (`2f705e5`), `thoupay-swagger` in realm export (`1ffc73a`), Swagger UI login (`24cab07`).
  Should fixes done: converter injected, DEBUG logger → `AuthProblemDetailHandler`.
- Swagger: `identity/security/OpenApiConfiguration` (`@OpenAPIDefinition` global `keycloak` requirement + `@SecurityScheme` OAUTH2 auth-code),
  URLs `app.auth.authorization-url` / `token-url` built from `issuer-uri` (browser-facing → correct), springdoc PKCE on,
  `client-id: ${AUTH_SWAGGER_CLIENT_ID:thoupay-swagger}`, `persist-authorization: true` (localStorage, local only), `/swagger-ui.html` public.
  Proof: Swagger Authorize as `customer` → `/me` 200 `roles: ["CUSTOMER"]`. Test on `/v3/api-docs` `authorizationUrl` endsWith `/protocol/openid-connect/auth`, seen red.
- Corrected along the way: added `localhost:8080` to API CORS (not needed, same origin) → removed; `pre-loading-enabled` (they thought it fails startup;
  it runs in a background thread → only logs) → removed, test instead; own keys under `springdoc.*` → moved to `app.auth.*`;
  **derived `jwk-set-uri` from issuer** → reverted (design Q1: issuer = public name, jwk = internal address). They pushed back
  ("we'll bind service name in compose") → explained `iss` mismatch + browser can't resolve `keycloak:8080`; they accepted. Re-check when the API runs in Compose.
- Developer wants explanations as short bullets under small bold headings (memory updated).
- **Next (start here):** PR #18 body (self-check block, Refs, ACs + pasted proof, AC 3 Decision line, title `feat(WAL-0.5): …`), then code review round 2.
  Hold nits from round 1 review.md + `BackendApplication` lost its final newline, `OpenApiConfiguration` lives in `identity.security` (app-wide → config package per D34?).

## 2026-12-06 earlier update
- **AC 1 list ✅ done (developer's code, green, not committed when last checked).** `testMeApiWithoutRoles` (no realm_access → 200,
  `isArray()` + `isEmpty()`; first version used only `isEmpty()`, which passes on missing/null → explained). 401 tests now hit `/api/v1/me`.
  `testMeApiWithForeignSignature`: second key pair via their extracted helpers `JwtEncryptionGenerator` / `JwtGenerator`, red check seen
  (trusted encoder → "expected 401 but was 200"). Own `identity/security/ProblemDetailAuthenticationEntryPoint`: delegates to
  `BearerTokenAuthenticationEntryPoint` first (keeps `WWW-Authenticate`, RFC 9110 MUST), static detail, reason logged at DEBUG
  (`addKeyValue("reason")` + `{}` placeholder: default console pattern doesn't print key-values). Registered inside `oauth2ResourceServer(...)`
  (covers no-header too). Shared `expectUnauthorized(token)` checks status, problem+json, title, literal detail, header.
  Bugs they hit: `setDetail(authException.getMessage())` (leak), `setBearerAuth(null)` sends `Bearer null` → fixed with `hasText`.
  They also split `SecurityConfiguration` into `identity/security/*Customizer` classes (review at PR time).
- Explained in chat: zero trust for money → **D33** (`602ed6d`); body signing (HMAC) only server-to-server; tampered `toWallet` cases
  (user / MITM / XSS) → step-up auth (OTP, "send $100 to W-9?") planned as PO requirement change on the transfer ticket;
  `problem+json` purpose; tests protect the contract.
- Claude slip: a docs commit picked up staged code once; undone with `reset --soft` (always commit docs with `-- <path>`).
- Hold nits for code review: `JwtEncryptionGenerator` name (signing ≠ encryption), helpers in root test package, `JsonMapper.shared()` vs
  injected mapper, DisplayNames ("testMeApiWithForeignSignature", duplicate "assert status 401/200"), earlier nits below.
- (Old, done) AC 1 committed by developer (`9c9b623`, also carries the cheatsheet deletion). Now **AC 2**: OPS_ADMIN-only endpoint, CUSTOMER → 403
  `problem+json` (own `AccessDeniedHandler`, same pattern), then AC 3 (PR line why no real Keycloak in tests).
- `pkce-cheatsheet.puml` deleted on purpose by the developer; links now point to `pkce-verifier-challenge.puml`.

## 2026-12-05 update
- Step 1 (Keycloak DB user) ✅ committed `2259d18` + runbook row `320e20a`.
- Learned PKCE by chat (apple = verifier, juice = challenge, hashing ≠ encryption). Diagrams: `docs/learning/keycloak-and-vault/diagram/` in numbered topic folders, index `diagram/README.md`.
- **D32** (tech lead call): browser PKCE now, BFF for production; own ticket before Phase 9.
- Built by hand in the admin UI, verified by Claude through the admin API: realm `thoupay`, 5 realm roles, user `customer` (CUSTOMER, password set,
  no required actions), client `thoupay-customer-web` (public, standard flow only, redirect `http://localhost:5173/*`, web origin `http://localhost:5173`).
- Then fixed + verified by API: PKCE S256 on both web clients (login without challenge → `Missing parameter: code_challenge_method`);
  `thoupay-admin-web` (5174, made by export/import, first import kept 5173 → fixed); `thoupay-api` confidential, no flows, empty redirect/origins.
  Seed users: `customer`, `merchant`, `ops-admin`, `finance-admin`, `auditor`, `no-role` (only default-roles), all with passwords (first try: 4 had none).
- **Next (start here):** export the realm with `kc.sh export --realm thoupay --users realm_file` → `infra/compose/keycloak/import/` in git,
  mount it + `--import-realm`, prove on a fresh Keycloak DB. Watch: the export holds password hashes + the `thoupay-api` secret (local only, say so in the runbook).
  2026-12-05: export committed `6965261` (Claude wrote `export-realm.sh` (strips keys/secrets via jq in Docker, fails if any left) + README).
  Compose: `--import-realm` + `./keycloak/import:/opt/keycloak/data/import:ro` (uncommitted when last checked). Proved on a throwaway Keycloak
  (port 8001): realm, 5 roles, 6 users, 3 clients, PKCE forced, new keys + new `thoupay-api` secret. First try ran from the repo root →
  empty mount, "Import finished successfully" with 0 realms → lesson: check the result, not the log.
  Compose import committed `abd7f1b`. Claude reset test passwords to `<username>-local`, added email/first/last name (KC 26 "Verify profile"
  blocked logins), proved a full PKCE login by curl, re-exported (`e44559f`), wrote runbook section (`a6b2dfe`).
  **Design chat (design.md is git-ignored, local):** Q1 ✅ jwk-set-uri (reach) vs issuer-uri (name on card) from env vars + pin `KC_HOSTNAME=http://localhost:8000`
  (developer pushed for "one consistent name" → good, led to pinning). Q2 ✅ keep Spring 60 s grace; NTP is the real fix; they noticed grace doesn't
  fully solve it. Q3 ✅ CORS allow only 5173/5174 from env var, never `*`. Section 3 ✅: `realm_access.roles` + allow-list (enum) → `ROLE_*`;
  no roles / missing `realm_access` → `[]` + WARN; 401/403 via `AuthenticationEntryPoint`/`AccessDeniedHandler`, general detail + traceId, reason in log;
  tests = own test RSA key signs tokens (not `jwt()`, it skips the decoder; they'd never written Spring Security tests). Section 4 filled by Claude.
  **2026-12-05 later: design ✅ APPROVED round 1** (`ffdfbfe`, review.md). Goal, risk (Keycloak down → alert, NOT readiness: they first said readiness,
  same trap as Vault, corrected by reasoning), defaults (5 min token, 60 s grace). Review answers: public paths, `preferred_username`, stateless + CSRF off
  (new diagram `stateless-and-csrf.puml`; asked about XSS token theft → explained CSP/short token/BFF), traceId → WAL-0.6, Swagger = own client
  `thoupay-swagger` (PKCE; first reason "hides APIs" was wrong, corrected). **Next: code AC 1.** First step: add the OAuth2 resource server dependency.
  Watch: the new `thoupay-swagger` client must be made by hand + re-exported (needs web origin `http://localhost:8080`, likely CORS gotcha).
  **Code progress (developer's, uncommitted):** starter added; `config/SecurityConfiguration` (CSRF off, STATELESS, open paths, anyRequest authenticated,
  `oauth2ResourceServer(jwt)`); yml `issuer-uri`/`jwk-set-uri` from `${AUTH_ISSUER_URI:...}` / `${AUTH_JWK_SET_URI:...}` (they pushed back on
  `KEYCLOAK_*` names: "might change provider" → accepted, `3a76427`). Build: only `/does-not-exist` red (401, needs a test card). Learned: 403 without
  a login method = `Http403ForbiddenEntryPoint`; own chain drops Boot's default; env var needs full `SPRING_` name.
  Nits for code review (hold): `requestMatchers(String...)` is enough (no `PathPatternRequestMatcher.pathPattern`), `@EnableWebSecurity` not needed in Boot.
  New diagrams (in `diagram/`): `stateless-and-csrf`, `resource-server-flow`, `security-filter-chain`, `cors`, `test-card-printer`,
  `how-spring-security-works`, `spring-security-layers`. Rule: explain what/why BEFORE each task. **Plain tech terms** (JWT token, real class names),
  no card/guard/door words unless asked (developer was confused by the mix).
  Test progress: `JwtTestConfiguration` (KeyPair bean, `NimbusJwtEncoder`, test `JwtDecoder` + `createDefaultWithIssuer(issuer from yml)`; first tried
  Nimbus `DefaultJWTClaimsVerifier` → explained it differs from prod). Hold nits: `initialize(2048)`, rename `keyPairGenerator` → `keyPair`.
  **2026-12-05 evening (AC 1 code, uncommitted):** proven red+green: wrong issuer 401, expired 401 (2 min > 60 s grace), no header 401, valid 404.
  `identity/Role` enum (moved out of `identity.enumeration`: Modulith subpackage = internal), `KeycloakJwtAuthenticationConverter` (whole
  `Converter<Jwt, AbstractAuthenticationToken>`, allow-list via `Role.getRole`, `ROLE_` prefix, WARN with `addKeyValue("sub")`).
  Bugs they hit: `return null` for no realm_access; then one-arg `JwtAuthenticationToken(jwt)` = NOT authenticated → 403 (found by the
  404 test, they found `setAuthenticated(true)` missing themselves) → fixed with `(jwt, List.of())`. `/api/v1/me` in `identity.controller.MeController`,
  `MeRecord.from(JwtAuthenticationToken)` reads `getAuthorities()` (first version re-parsed claims = 2 sources of truth; then `"ROLES_"` typo found only by hand).
  `KeycloakJwtAuthenticationConverterTest` (they chose `jwtEncoder` + full context over hand-built `Jwt`; fine) with `containsExactly("ROLE_CUSTOMER")`.
  `./gradlew clean test` green (8 executed). Gave logging standard (tech lead call): ECS JSON in WAL-0.6, SLF4J fluent `addKeyValue`, levels, never log tokens/PII.
  Developer's own lib `thoueasy-pipeline` removed from build: parked until the first multi-step business ticket (see memory), they spent 7 days on it.
  Done later: `testMeApi` with `["CUSTOMER","offline_access"]` + `Matchers.contains`, red with the `ROLES_` typo ("USTOMER"), `MeRecord` uses
  `startsWith(ROLE_PREFIX)` + `substring(ROLE_PREFIX.length())`. Green. Developer pushed back on a separate no-role `/me` test ("already covered by
  404 test") → kept it (AC is about the body `roles: []`; hidden coverage), dropped its red check. They were tired, stopped ~midnight.
  **Next (start here), AC 1 remaining list (agreed):** 1. `testMeApiWithoutRoles` (no realm_access → 200, `roles: []`, no red check needed)
  2. expired + no-token tests → URL `/api/v1/me` 3. token signed with a different RSA key, right issuer → 401 4. own `AuthenticationEntryPoint`
  → 401 `problem+json`, assert content type. Then AC 2 (OPS_ADMIN-only endpoint, CUSTOMER → 403 problem+json), AC 3 (one PR line why no real Keycloak).
  Hold nits: unused imports (converter, MeController), `jakarta.annotation.Nonnull` vs jspecify, `MeRecord` → `MeResponse`, `KeycloakParameters` renamed `JwtParameters`?
  Developer got frustrated when Claude dropped tech labels ("why you always mix everything") → one thing per message.
  `login-pkce.puml` = the one growing story diagram; add each new concept there. **Superseded 2026-12-06:** no metaphors at all
  (no guard/door/card/apple), plain tech names only; all diagrams rewritten (`e0cdb46`).
  Developer asked "what if we miss a secret?" → follow-up (tech lead call): add **gitleaks** secret scanning to CI (+ optional pre-commit hook)
  after WAL-0.5; a leaked secret is rotated, not just deleted from git.
  Hold for AC 1: `no-role` still has `default-roles-thoupay` (offline_access, uma_authorization) in the token → mapping must keep only business roles.

## Older: WAL-0.5 Keycloak, step 1 = Keycloak's own DB user
Branch `feature/WAL-0.5-keycloak` (ticket says `...-keycloak-auth`; harmless). Overview given in chat. Ticket port fixed 8080 → 8000 (`5ea6b20`).
New date for WAL-0 not picked yet ("decide at the end of a session once we see the pace"); Sun 2026-12-06 will slip.

### Done by hand on their machine
- `\du` showed only `admin` (superuser), used by both app and Keycloak. Created `thoupay_auth_user` (their name, not `keycloak`), owner of `thoupay_auth`.
- **Surprise learned:** Postgres gives CONNECT on every DB to `PUBLIC` → the new user could enter `thoupay`. `REVOKE CONNECT ON DATABASE thoupay FROM PUBLIC`
  → proved `permission denied for database "thoupay"` ✅ (the ticket's proof).
- `.env`: `AUTH_DB_USER` / `AUTH_DB_PASSWORD`. Compose Keycloak `KC_DB_USERNAME/PASSWORD` → `${AUTH_DB_*}`.
- Keycloak crashed (`permission denied for table databasechangelog`, 101 tables owned by `admin`). **They fixed it alone without telling**: generated
  `ALTER TABLE ... OWNER TO` with `SELECT format(...)` (Claude found it in the logs and asked). Taught: good DBA trick; avoid `REASSIGN OWNED BY admin`
  (also moves DB ownership); on a fresh volume order is right, so the fix is a one-time repair (they reasoned this correctly).
- Proved via `pg_stat_activity`: `thoupay_auth_user | thoupay_auth | 5`, `admin | thoupay | 11` (10 Hikari + the query).

### Uncommitted (developer's work in progress, not committed)
- `infra/compose/db/init/02-create-auth-user.sh` (staged; Claude gave it: psql `-v user/pw` + `:"user"` / `:'pw'`, CREATE ROLE, ALTER DATABASE owner,
  REVOKE CONNECT on `thoupay` and `thoupay_auth` from PUBLIC).
- `docker-compose.yaml`: Keycloak uses `AUTH_DB_*`; init mount is now the whole folder `./db/init:...:ro`.
- **They said "done" but these are missing (checked git diff):** `AUTH_DB_USER/PASSWORD` not added to the **postgres** service `environment:` (script would fail
  with unbound variable), and `infra/compose/.env.example` has no `AUTH_DB_*` lines. Raise first thing tomorrow: "show me the diff" before moving on.

### Next step (start here)
1. Ask them to run `git diff` and spot what's missing (postgres env + `.env.example`). 2. Throwaway test on an empty volume (command was given, not run):
`MSYS_NO_PATHCONV=1 docker run --rm -d --name pg-init-test -e POSTGRES_USER=admin -e POSTGRES_PASSWORD=test -e POSTGRES_DB=thoupay -e AUTH_DB_USER=thoupay_auth_user
-e AUTH_DB_PASSWORD=test-pw -v "$(pwd)/db/init:/docker-entrypoint-initdb.d:ro" postgres:18.1-alpine` from `infra/compose`, then `docker logs pg-init-test`.
Possible gotcha: CRLF line endings in the `.sh` written on Windows (`$'\r': command not found`) → let them hit it, then `.gitattributes` `*.sh text eol=lf`.
Then prove: new user can't connect to `thoupay`; `docker stop pg-init-test`. 3. Runbook line: existing volumes need the one-time ALTER TABLE repair.
4. Then realm import file (scope item 1).
- New working rule (memory): every command gets one pinpoint line per part/flag. They asked for it today.

## WAL-0.4 ✅ merged 2026-12-03
WAL-0.4 squash-merged as `a11f0ee feat(WAL-0.4): Vault secrets + health groups. (#17)`, approved in 1 review round.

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
