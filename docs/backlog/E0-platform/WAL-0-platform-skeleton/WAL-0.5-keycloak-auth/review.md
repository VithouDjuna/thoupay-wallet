# WAL-0.5 review

## Design review, round 1 (2026-12-05)
**Verdict:** 🟡 Almost. Strong design (issuer split, allow-list roles, real token checks in tests). 1 Must fix, then ✅.

### Must fix
- design.md §3: no list of **public paths**. Once Spring Security is on, every path needs a token, including `/actuator/health/**`
  → k8s probes get 401 → pods never ready / get restarted. → Do: add a row "Public paths" (health probes, `/v3/api-docs/**`, `/swagger-ui/**`; everything else needs a token).
  ✔ Proof: a test calls `/actuator/health/liveness` with no token → 200.

### Should fix (decide in design, short line each)
- design.md §3: `/me` "username" comes from which claim? → Do: say `preferred_username` (not `sub`, not `name`). ✔ Proof: AC 1 test asserts `username: "customer"`.
- design.md §3: session + CSRF not decided. → Do: stateless (no session), CSRF off because there are no cookies, only `Authorization` header. ✔ Proof: response has no `Set-Cookie: JSESSIONID`.
- design.md §3: `traceId` in the 401/403 body, but there is no tracing in `build.gradle` yet. → Do: pick the source (e.g. Micrometer Tracing now, or a request-id filter until WAL-0.6 brings trace IDs). ✔ Proof: the same id is in the body and the log line.
- design.md §3: Swagger UI "can call `/me` with a token" (scope), not designed. → Do: HTTP bearer scheme, paste a token from the runbook curl; no Swagger OAuth client. ✔ Proof: screenshot/`/v3/api-docs` shows `securitySchemes.bearerAuth`.

### Follow-ups (not blocking)
- Audience (`aud`) not checked: any token from realm `thoupay` is accepted, whatever client it was issued for. Later: audience mapper `thoupay-api` + validator.
- Keycloak alert (Prometheus) together with the Vault alert.
- gitleaks in CI (already agreed).
