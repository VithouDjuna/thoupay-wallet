# Sprint 0 decisions

> Decided 2026-11-24 in the Sprint 0 discussion. Later decisions get their own ADR in this folder (`ADR-<nnn>-<slug>.md`).

### Project and repo
| # | Topic | Decision |
|---|---|---|
| D1 | Name | **ThouPay Wallet** (`thoupay-wallet`), GitHub `VithouDjuna/thoupay-wallet` |
| D1a | Location | `C:\Users\thenc\thoupay-wallet`, a standalone git repo isolated from other projects |
| D2 | Build tool | Gradle, **Groovy DSL** (changed from Kotlin DSL 2026-11-24 after the developer pushed back: a Java team reads Groovy without learning Kotlin syntax) |
| D3 | Layout | Monorepo: `backend/` (developer), `frontend/` (Claude), `infra/`, `docs/{product,architecture,backlog,decisions,runbooks,postmortems}` + `docs/roadmap.md` |
| D4 | Branching | Trunk-based (`main`), `feature/WAL-<n>-<slug>` (sub-tickets: `feature/WAL-<n>.<m>-<slug>`), squash-merge, Conventional Commits |
| D5 | Language | English for tickets, reviews and docs |

### Way of working
| # | Topic | Decision |
|---|---|---|
| D6 | Definition of Done | Option A: a minimal platform (Postgres, Keycloak, Vault, ELK, Prometheus, Grafana) in Sprint 0 (WAL-0); full DoD from ticket 1 |
| D7 | Backend reviews | `review.md` in the ticket folder: a short checklist grouped by severity (Must fix / Should fix / Also missing / Nits), one line per finding `file:line: problem → fix` (2026-11-24) |
| D8 | Frontend changes | A branch per change + `frontend.md` in the ticket folder, or `docs/backlog/frontend-changes/FE-<n>-<slug>.md` if not tied to a ticket (what, why, what to learn). The developer merges |
| D9 | Feedback style | Direct. Claude says so when work looks junior |
| D10 | Discussion log | `discussion.md` is rewritten after each conversation to show the current state |
| D10a | Backlog layout | `docs/backlog/E<n>-<epic>/WAL-<n>-<slug>/` with `ticket.md`, `design.md`, `review.md`, `frontend.md` (`design.md` back since D31). A big story is split into sub-ticket folders `WAL-<n>.<m>-<slug>/` with the same files, and one PR each. Index in `docs/backlog/README.md` (2026-11-24) |

### Time
| # | Topic | Decision |
|---|---|---|
| D11 | Capacity | 2 h every weekday, up to 6 h per weekend day (about 22 h/week) |
| D12 | Milestone 1 | 2026-12-31: Phases 0–2 done (platform skeleton, wallet, ledger, safe transfers, first drill) |
| D13 | Public launch | Around May 2027 |

### Developer background
| # | Topic | Answer |
|---|---|---|
| D14 | Used in production | Redis, Keycloak, Vault, only as set up by DevOps |
| D15 | Incidents seen | Pod restarts; a tech lead found the root cause |
| D16 | Weak areas | Concurrency, transactions, k8s, observability, security, system design |
| D17 | Testcontainers | Never used |

### Machine and tools
| # | Topic | Decision |
|---|---|---|
| D18 | Machine | Laptop: 16 GB RAM, 12 CPUs, Windows 11 + WSL2 + Docker |
| D19 | Docker memory | No `.wslconfig` (~8 GB default). Known OOM risk |
| D20 | Compose | Profiles `core`, `observability`, `messaging`; Elasticsearch heap capped at 1 GB |
| D21 | JDK | JDK 21 via IntelliJ (`~/.jdks/openjdk-21.0.2`); set `JAVA_HOME` before the first drill |
| D22 | Tools later | `k3d` + Helm in Phase 5, `k6` in Phase 8 |

### Frontend
| # | Topic | Decision |
|---|---|---|
| D23 | Apps | `frontend/customer` and `frontend/admin`, separate Keycloak clients |
| D24 | Stack | React + TS + Vite, TanStack Query, React Router, Tailwind + shadcn/ui, `openapi-typescript`, `oidc-client-ts` (PKCE) |
| D25 | Brand | ThouPay; Claude chooses the look |
| D26 | API contract | RFC 9457 `problem+json`, pagination on every list, `Idempotency-Key` on every money-moving POST, money as string decimals, ISO-8601 UTC |

### Architecture
| # | Topic | Decision |
|---|---|---|
| D27 | Auth timing | Keycloak + basic roles in Phase 0/1; fine-grained roles, Vault rotation, rate limits in Phase 3 |
| D28 | Early drills | JVM/DB-level on Docker Compose; pod-level drills after Phase 5 |
| D29 | Currency | **USD only (Q2 = A, 2026-11-24).** A `currency` column (ISO 4217, always `USD`) is stored wherever money is stored |
| D30 | Workflow | *Superseded by D31.* No separate design step (2026-11-24, developer's call). Ticket → implement → PR with a "Decisions" section answering the ticket's edge cases → code review |
| D31 | Workflow | **The design step is back (2026-11-26, developer's call after the WAL-0.1 retro).** Ticket → `design.md` (30–45 min timebox) → design review ✅ → code + draft PR with self-check → code review ✅ → frontend → merge. Reason: WAL-0.1 took 9 rounds, mostly because decisions and proof were missing, not because of the code. Starts with WAL-0.2 |
| D32 | Browser login | **Tech lead call (2026-12-05).** Local dev and WAL-0.5: browser apps are public clients with Authorization Code + PKCE, and tokens live in the browser. **Production: BFF (Backend For Frontend).** A Spring Boot gateway does the login as a confidential client and keeps the tokens on the server. The browser only gets an `HttpOnly` session cookie, so an XSS script has no token to steal. Reason: a wallet moves money, and the IETF guidance for browser apps recommends BFF for high-risk apps. The API (resource server) stays the same: it still checks a JWT. Gets its own ticket before Phase 9 (public demo) |
| D33 | Zero trust for money | **Tech lead call (2026-12-06), asked by the developer.** Yes, as a rule for every money ticket: the backend trusts nothing the client sends. Who acts = JWT `sub` (never a body field); the server checks ownership, amount (> 0, limits), balance and status; every money write needs an `Idempotency-Key`; every money change gets an audit/ledger row. HTTPS everywhere (k8s ingress), and later service-to-service TLS. **Not doing:** request-body signing (HMAC) from the browser, because a key in the frontend is readable in DevTools and proves nothing. HMAC body signing comes only for server-to-server calls (e.g. a payment provider webhook), if such a ticket appears. Each money ticket's `design.md` must answer "what if the user edits the body / sends it twice?" |
| D34 | Shared code in modules | **Tech lead call (2026-12-06), asked by the developer.** Config, constants and properties live **in the module that uses them** (e.g. CORS → `identity.security`, `@ConfigurationProperties(prefix = "app.cors")`). Nothing in the root package except `BackendApplication`. Only code that **2+ modules really use** goes into one `shared` module (`@ApplicationModule(type = OPEN)`), e.g. `Money`, `ProblemDetail` helpers later. **No `utils`/`common` dumping ground.** `ApplicationModules.verify()` must stay green |
| D35 | Login page UI | **Tech lead call (2026-12-06), asked by the developer.** Login uses **Keycloak's own hosted login page** (default theme): our apps redirect to Keycloak, the user types the password there, Keycloak redirects back with a code. Our apps never see the password and never render a login form. **Keycloakify** (build a custom Keycloak theme in React) is **not now**: it only changes how the Keycloak page looks, adds a theme build + deploy step, and teaches nothing about auth. Possible later as frontend polish before Phase 9 (public demo), Claude's work. A custom login form inside our React app (password grant) is **never**: it is removed in OAuth 2.1 and would put passwords in our code |

### Deferred (required inputs to later `design.md` files; "I don't know yet" won't pass review)
| Topic | Comes back in |
|---|---|
| Balance model (derived vs. stored) and locking | WAL-2 design (ledger), becomes ADR-001 |
| Why Kafka + outbox instead of a DB queue | Phase 4 design |
| PII encryption (fields, keys, searching by phone) | The first ticket that stores phone/KYC data |
| SLO (99.9% isn't possible on one node) and the 200 TPS definition | Phase 5 and Phase 8 |
| Public demo abuse (open sign-up or demo accounts) | Phase 9 |
| Hosting, domain, SMTP, production logging | Phase 9 |
