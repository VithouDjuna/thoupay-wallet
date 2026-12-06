# WAL-0.5 review

## Code review, round 2 (2026-12-06, PR #18, head `24cab07`)
**Update 2026-12-06: ✅ APPROVED, round 2.** PR body fixed (title, AC 1 test names, Decisions). Coaching, not blocking: AC 3 Decision gives the
why (speed) but not the cost (tests never see a real Keycloak token: claim shape, key rotation); issuer Decision names the problem, not the
choice (two env vars: public name vs internal address). Frontend + runbook (DoD, Claude's part) follow in Claude's own PR; ticket closes after that.

**Verdict (before the body fix):** 🔶 **Code approved, PR body not yet.** CI green (verify, backend, changes). All 4 Must fix + 3 Should fix from round 1 done and proven
(public path test, CORS allow/deny tests, Swagger PKCE login + `/v3/api-docs` test seen red, wrong-issuer test, converter injected, DEBUG logger).
Good: held the issuer vs `jwk-set-uri` split after a pushback, `@Validated` + `@NotEmpty` on CORS origins (fails at startup, not at runtime).

### Must fix (PR body only)
- PR body: no `## Decisions` section, but AC 3 says "see Decisions" (merge gate). → Do: add Decisions: AC 3 (own RSA key, no real Keycloak: why + what we lose), issuer vs `jwk-set-uri` split, roles allow-list. One line each, "chose X because Y; cost Z". ✔ Proof: PR page shows it.
- PR title still `feature(WAl-0.5): …` (squash commit takes it). → Do: `feat(WAL-0.5): Keycloak JWT auth, roles, Swagger login`. ✔ Proof: PR page.
- AC 1 "other realm → 401" points at `testUnknownOrigin`, which is the CORS test. → Do: `testMeApiWithWrongIssuer` + `testMeApiWithForeignSignature`. ✔ Proof: PR page.

### Nits (follow-ups, not blocking)
- New tests have no `@DisplayName` (`testCorsOrigin`, `testUnknownOrigin`, …); old ones still say "assert status 401/200".
- `CorsHttpSecurityCustomizer`: `public` constants `IDEMPOTENCY_KEY`, `ALLOW_*` → private, or shared constants per D34; no `setMaxAge` (browser preflights every call).
- ~~`OpenApiConfiguration` → config package (D34).~~ Withdrawn: D34 says config lives in the module that uses it; the security scheme is identity's → `identity.security` is right.
- `BackendApplication.java` lost its final newline (noise diff).
- Round 1 nits still open: `ROLE_` in two places, `MeRecord` → `MeResponse`, `JwtEncryptionGenerator` → `JwtSigningKeys`, helpers to `support/`, `@EnableWebSecurity`, jspecify.

## Code review, round 1 (2026-12-06, PR #18, head `79a6367`)
**Verdict:** 🔶 **Not yet.** CI green, AC 1–3 proven (each 401/403 test seen red once). Blocked by the empty PR body and two scope items.
Strong points: delegate-not-replace for 401/403, literal `detail` asserted, `Bearer null` bug found, `isArray()` gap closed.

### Must fix
- PR #18 body is empty (no Refs, ACs, proof, Decisions); title `feature(WAl-0.5)`. → Do: self-check block + AC 3 Decision line; title `feat(WAL-0.5): …`. ✔ Proof: PR page shows it.
- `AuthorizedHttpRequestsCustomizer.java:10`: public paths have no test (design Must fix). If health is ever dropped from the list, k8s probes get 401 → pods never ready. → Do: test `/actuator/health/liveness` with no token → 200. ✔ Proof: remove the path → red → put back.
- Scope: no CORS config (design Q3: only 5173/5174 from an env var, never `*`). The frontend can't call `/me` without it. → Do: `CorsConfigurationSource` from env var + `http.cors(...)`. ✔ Proof: test preflight `OPTIONS /api/v1/me` with `Origin: http://localhost:5173` → allowed; `Origin: http://evil.com` → 403.
- Scope: OpenAPI has no bearer scheme; Swagger UI can't log in (`thoupay-swagger` client, design answer B). → Do: `SecurityScheme` + springdoc OAuth2 PKCE config; create + re-export the client. ✔ Proof: `/v3/api-docs` has `securitySchemes`; Swagger "Authorize" → login → `/me` 200.

### Should fix
- `application.yml:46`: DEBUG level is set for `ProblemDetailAuthenticationEntryPoint`, which no longer exists (now `AuthProblemDetailHandler`) → the 401/403 reason is never logged. → Do: point it at the new class, or `identity.security`. ✔ Proof: a 401 by curl shows "Authentication failed: …" in the console.
- `OAuth2ResourceServerCustomizer.java:17`: `new KeycloakJwtAuthenticationConverter()` while the class is a `@Component` (line 23) → two instances, the bean is unused. → Do: inject it, or drop `@Component`. ✔ Proof: one instance (constructor injection compiles).
- `ApiEndpointTest`: no wrong-issuer test (the design's main edge case, proved only by hand). → Do: right key, `iss` = other realm → 401 via `expectUnauthorized`. ✔ Proof: seen red with the right issuer.

### Nits
- `JwtParameters.ROLE_PREFIX` and `Role.getGrantAuthority()` both hold `"ROLE_"` → use one.
- `MeRecord` → `MeResponse`; `JwtEncryptionGenerator` → `JwtSigningKeys` (signing ≠ encryption); test helpers into `support/`.
- `AuthProblemDetailHandler`: `public` class/methods can be package-private; `JsonMapper.shared()` → inject Spring's `JsonMapper`.
- `@EnableWebSecurity` not needed in Boot; `jakarta.annotation.Nonnull` → `org.jspecify.annotations.NonNull`.
- DisplayNames: "testMeApiWithForeignSignature", several identical "assert status 401/200" → say the case.

## Design review, round 1 (2026-12-05)
**Verdict:** ✅ **Approved 2026-12-05, round 1.** Strong design (issuer split, allow-list roles, real token checks in tests).
Must fix + all Should fix answered in the same chat (see "Answered in chat"). Code can start.

### Must fix
- design.md §3: no list of **public paths**. Once Spring Security is on, every path needs a token, including `/actuator/health/**`
  → k8s probes get 401 → pods never ready / get restarted. → Do: add a row "Public paths" (health probes, `/v3/api-docs/**`, `/swagger-ui/**`; everything else needs a token).
  ✔ Proof: a test calls `/actuator/health/liveness` with no token → 200.

### Should fix (decide in design, short line each)
- design.md §3: `/me` "username" comes from which claim? → Do: say `preferred_username` (not `sub`, not `name`). ✔ Proof: AC 1 test asserts `username: "customer"`.
- design.md §3: session + CSRF not decided. → Do: stateless (no session), CSRF off because there are no cookies, only `Authorization` header. ✔ Proof: response has no `Set-Cookie: JSESSIONID`.
- design.md §3: `traceId` in the 401/403 body, but there is no tracing in `build.gradle` yet. → Do: pick the source (e.g. Micrometer Tracing now, or a request-id filter until WAL-0.6 brings trace IDs). ✔ Proof: the same id is in the body and the log line.
- design.md §3: Swagger UI "can call `/me` with a token" (scope), not designed. → Do: HTTP bearer scheme, paste a token from the runbook curl; no Swagger OAuth client. ✔ Proof: screenshot/`/v3/api-docs` shows `securitySchemes.bearerAuth`.

### Answered in chat (2026-12-05)
- ✅ Public paths: `/actuator/health/**`, `/swagger-ui/**`, `/v3/api-docs/**`; everything else needs a token.
- ✅ `username` = `preferred_username`; other tables store `sub`.
- ✅ Stateless + CSRF off (CSRF back on if the token ever moves into a cookie, BFF D32).
- ✅ Swagger: B, own public client `thoupay-swagger` (PKCE), no copy-paste. First reason given ("hides the APIs") was wrong: `/v3/api-docs/**` is
  public either way; hiding = `springdoc.api-docs.enabled=false` in production. Kept B for the right reason after the correction.
- ✅ `traceId`: left out of 401/403 for now, added in WAL-0.6 (developer: "focus on Keycloak first").

- ✅ Env var names: developer pushed back on `KEYCLOAK_*` ("we might change provider") → accepted as `AUTH_ISSUER_URI` / `AUTH_JWK_SET_URI`.

### Follow-ups (not blocking)
- Found 2026-12-06 (wrong-issuer red check gave 200 for a token **without `exp`**): Spring checks `exp` only if present, so a never-expiring token
  is accepted. Keycloak always sets `exp`; defence in depth = add `JwtClaimValidator` requiring `exp` + a test.
- WAL-0.6: add `traceId` to the 401/403 `problem+json` body + log line.
- Audience (`aud`) not checked: any token from realm `thoupay` is accepted, whatever client it was issued for. Later: audience mapper `thoupay-api` + validator.
- Keycloak alert (Prometheus) together with the Vault alert.
- gitleaks in CI (already agreed).
