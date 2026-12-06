# Security and Keycloak diagrams (WAL-0.5)

Read the folders in number order. Open a `.puml` in IntelliJ (PlantUML plugin) to see the picture.

| Folder | Diagram | What it answers |
|---|---|---|
| `1-login-story/` | `login-pkce.puml` | The whole login story, start to end: PKCE, token checks, refresh, logout. Links to the detailed diagrams below. |
| `2-pkce/` | `pkce-verifier-challenge.puml` | How the code_verifier and code_challenge are made and checked. |
| | `pkce-attack-without-vs-with.puml` | A stolen authorization code: the attack without PKCE vs with PKCE. |
| `3-browser-security/` | `cors.puml` | CORS: preflight, why evil.com is blocked, why curl ignores it. |
| | `preflight.puml` | One `fetch()` = 2 requests: the OPTIONS preflight (no JWT token) and the real call; what the CORS tests copy. |
| | `stateless-and-csrf.puml` | Why no session (stateless) and why CSRF protection is off. |
| `4-spring-security/` | `resource-server-flow.puml` | What the `oauth2-resource-server` starter adds, as one request flow (401 / 403 / 200). |
| | `security-filter-chain.puml` | The `SecurityFilterChain` bean: filter order, public paths, our rules, first match wins. |
| | `how-spring-security-works.puml` | One request step by step: no JWT -> 401, valid JWT -> 404. |
| | `spring-security-layers.puml` | Every layer from Tomcat to the controller, and who configures each one. |
| | `bearer-auth-classes.puml` | Class diagram: interfaces vs implementations (`AuthenticationManager` -> `ProviderManager` ...). |
| `5-testing/` | `test-token-signing.puml` | Testing without Keycloak: test RSA key, `JwtEncoder`, test `JwtDecoder` + validators, which test proves what. |
| `6-swagger/` | `swagger-login.puml` | Swagger UI login: OpenAPI security scheme, springdoc PKCE config, client `thoupay-swagger`, Keycloak CORS gotcha. |

New security or Keycloak diagrams go into the matching folder (or a new numbered one), and get a row here.

**Writing style (since 2026-12-06):** plain technical names only (access token, Keycloak, Spring Boot API, code_verifier),
no stories or metaphors. Every term is explained in plain words the first time it appears in a diagram, so each diagram
can be read on its own.
