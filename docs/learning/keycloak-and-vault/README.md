# Keycloak and Vault, explained from zero 🔑🔐

> **For:** WAL-0.3 (you are adding them to Compose now), then [WAL-0.4](../../backlog/E0-platform/WAL-0-platform-skeleton/WAL-0.4-vault-secrets-health/ticket.md) (Vault) and [WAL-0.5](../../backlog/E0-platform/WAL-0-platform-skeleton/WAL-0.5-keycloak-auth/ticket.md) (Keycloak).
> **Goal:** understand what each tool does and how they work inside, so you can design WAL-0.4 and WAL-0.5 yourself.
> These notes teach **how the tools work**. They do **not** make your ticket decisions.

## Read in this order
| # | Note | Time | What you learn |
|---|---|---|---|
| 1 | This page | 10 min | Why ThouPay needs both, and how they differ |
| 2 | [vault-basics.md](vault-basics.md) | about 1.5 h | Secrets, seal/unseal, tokens, policies, dev mode vs normal mode, Spring Cloud Vault |
| 3 | [keycloak-basics.md](keycloak-basics.md) | about 1.5 h | Realms, clients, users, roles, login flow, JWT tokens, Spring resource server |
| 4 | [frontend-auth-for-tech-leads.md](frontend-auth-for-tech-leads.md) | about 1 h | The frontend side of login (PKCE, refresh, logout), the decisions you own, what to tell a frontend team, how to review their PR |

Vault comes first because WAL-0.4 comes first, and because you are adding Vault to Compose right now.

---

## The big picture: two different questions

A payments app has to answer two different security questions all the time:

| Question | Who is asking | Tool |
|---|---|---|
| **"Who is this person, and what may they do?"** | A **human** using the web app | **Keycloak** |
| **"Where is the database password, and who may read it?"** | A **program** (your backend) | **Vault** |

People mix them up because both are about "security" and both hand out something called a **token**. But they protect different things.

### An analogy: a hotel 🏨
- **Keycloak is the reception desk.** A guest shows their passport (username + password). Reception checks it and gives the guest a **key card** (a token).
  The key card says "room 204, valid until Friday". Every door can read the card by itself. It doesn't need to phone reception each time.
- **Vault is the locked key cabinet in the staff office.** Staff (your programs) need the master keys to the boiler room and the safe (database passwords, API keys).
  The cabinet only opens for staff who prove who they are, gives each one only the keys they're allowed, and writes down who took what.

Guests never touch the key cabinet. Staff don't go through guest check-in. Two systems, two jobs.

### How they fit into ThouPay
```
START
  │
  │  (at app startup)
  ▼
Backend ──── "I am the wallet app, here is my credential" ────► VAULT
Backend ◄─── "here is the DB password" ───────────────────────── VAULT
Backend ──── connects with that password ───────────────────────► POSTGRES
  │
  │  (every time a user does something)
  ▼
Browser ──── username + password ───────────────────────────────► KEYCLOAK
Browser ◄─── access token (a signed JWT) ─────────────────────── KEYCLOAK
Browser ──── GET /api/v1/me  +  "Authorization: Bearer <token>" ─► Backend
Backend checks the token's signature by itself, then answers ──► Browser
END
```

Two things in this picture often surprise people:
1. **The backend talks to Vault mostly at startup**, not on every request. [Fact] Spring Cloud Vault loads the secrets into Spring's configuration when the app starts. (It can renew or refresh some secrets later, but that comes much later.)
2. **The backend does not ask Keycloak "is this token OK?" on every request.** [Fact] It downloads Keycloak's public keys once and checks the token's signature locally. That's why it's fast. The Keycloak note explains how.

### When you would NOT use them
| Tool | Overkill when… |
|---|---|
| Keycloak | One internal script with no human users. Or a tiny hobby app where a managed login service (Auth0, Cognito, Firebase) is simpler than running your own server |
| Vault | A single app with two secrets on a platform that already has a secret store you trust (for example a cloud provider's secret manager or Kubernetes Secrets with encryption) |

ThouPay uses both because the Sprint 0 tech stack requires them ([tech-stack.md](../../architecture/tech-stack.md)), and because companies like yours use them. That is a valid training reason.

---

## What's already in your Compose file, and what comes next
| Tool | WAL-0.3 (now) | Later |
|---|---|---|
| Keycloak | Runs, is healthy, stores its data in Postgres (database `thoupay_auth`) | WAL-0.5: realm `thoupay`, clients, roles, the backend checks tokens |
| Vault | Next step: add it, with a healthcheck and a volume | WAL-0.4: the backend reads its DB password from Vault |
