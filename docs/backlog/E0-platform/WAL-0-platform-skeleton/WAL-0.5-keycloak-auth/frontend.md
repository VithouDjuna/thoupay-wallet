# WAL-0.5 frontend: login + `/me` in both apps

Owner: Claude (frontend). Branch `feature/WAL-0.5-frontend`.

## What was built
- `frontend/` = npm workspaces (Node 24+ in CI, React 19, Vite 8, TypeScript 5.9):
  - `apps/customer-web` → http://localhost:5173, Keycloak client `thoupay-customer-web`
  - `apps/admin-web` → http://localhost:5174, Keycloak client `thoupay-admin-web`
  - `packages/shared` → login setup, typed API client, `/me` view, page frame (both apps use it)
- Login = Keycloak's own login page (D35), Authorization Code + PKCE (S256) with `oidc-client-ts` / `react-oidc-context`.
  The apps never see the password. Tokens are in `sessionStorage` (D32: browser tokens until the BFF ticket); refresh before expiry.
- After login both apps call `GET /api/v1/me` and show username, `sub` and roles.
- The admin app shows "No back-office access" when the user has none of `OPS_ADMIN`, `FINANCE_ADMIN`, `AUDITOR`.
  UI hint only: the API is the real check (`/api/v1/admin/**` → 403).
- API types are generated from `/v3/api-docs` (`npm run gen:api` → `packages/shared/src/api/schema.d.ts`, committed).
  A contract change shows up as a TypeScript error in CI, not as a bug in the browser.
- Errors: `problem+json` `title`/`detail` is shown as is. No response at all (API down or CORS) → "Cannot reach the API".
- CI: `.github/workflows/frontend-ci.yml` (only when `frontend/**` changes): `npm ci`, type-check, build both apps.
- Keycloak: both web clients got "Valid post logout redirect URIs" = `+` (logout used to end on a Keycloak error page). Running realm + export.

## Proof (2026-12-06, local stack)
Same flow as the browser, done with `infra/compose/keycloak/get-token.sh` logic (PKCE login on Keycloak's page → code → token → `/me`
with the app's `Origin`):

| App | User | `/me` | CORS `Access-Control-Allow-Origin` |
|---|---|---|---|
| customer (5173) | `merchant` | `{"username":"merchant","roles":["MERCHANT"]}` | `http://localhost:5173` |
| customer (5173) | `no-role` | `{"username":"no-role","roles":[]}` | `http://localhost:5173` |
| admin (5174) | `ops-admin` | `{"username":"ops-admin","roles":["OPS_ADMIN"]}` | `http://localhost:5174` |
| customer client, origin 5175 | - | Keycloak: `Invalid parameter: redirect_uri` (expected) | - |

Not done by Claude: clicking through in a real browser (needs the developer's machine). The `customer` password was changed
locally by the developer, so the seed password `customer-local` no longer works on this Keycloak.

## API issues (raised by the frontend, for the developer)
Not blocking WAL-0.5. Fix in the next backend PR that touches `identity`, or say why not.

- **`/api/v1/me` 200 is documented as `*/*`, not `application/json`.** The response is JSON, but the spec doesn't say so; a generated client
  in another language may treat it as text. → `@GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)`.
- **`sub`, `username`, `roles` are optional in the spec** (`sub?: string`). The API always sends them, but the frontend has to handle
  `undefined` for each one (`me.roles ?? []`). → mark them required (`@Schema(requiredMode = Schema.RequiredMode.REQUIRED)` on each record component);
  then I regenerate and remove the `??`.
- **401 and 403 are not in the spec.** The frontend only knows they are `problem+json` from reading your code. → document them once for all
  secured endpoints (an `OpenApiCustomizer` that adds `401`/`403` with `ProblemDetail` to every operation that needs a token).
- **The schema is called `MeRecord`.** The Java class name is now part of the contract: renaming the class (review nit `MeResponse`)
  renames the TypeScript type and breaks the frontend build. → rename now while only one client exists, or set `@Schema(name = "Me")`.

## Later (not WAL-0.5)
- Frontend tests (Vitest + Testing Library) start with the first screen that has logic (WAL-1 balance).
- Production build config (`.env.production`, real URLs) comes with the deployment ticket.
- BFF (D32) replaces browser tokens before Phase 9.
