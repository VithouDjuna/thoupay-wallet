# WAL-0.5 review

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
- WAL-0.6: add `traceId` to the 401/403 `problem+json` body + log line.
- Audience (`aud`) not checked: any token from realm `thoupay` is accepted, whatever client it was issued for. Later: audience mapper `thoupay-api` + validator.
- Keycloak alert (Prometheus) together with the Vault alert.
- gitleaks in CI (already agreed).
