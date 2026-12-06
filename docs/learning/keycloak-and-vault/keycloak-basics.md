# Keycloak, explained from zero 🔑

> **For:** WAL-0.3 (Keycloak in Compose, done ✅) and [WAL-0.5](../../backlog/E0-platform/WAL-0-platform-skeleton/WAL-0.5-keycloak-auth/ticket.md) (realm, JWT auth, `/api/v1/me`).
> Read the [overview](README.md) and [vault-basics.md](vault-basics.md) first.
> **Goal:** understand how login and tokens work inside, so you can design WAL-0.5 yourself.
> This note does **not** make your WAL-0.5 decisions (issuer mismatch, role mapping, test approach).
> **Time:** about 1.5 h, including the exercises in Part 13.
>
> **Tags used in this note**
> - **[Fact]**: documented behaviour you can rely on.
> - **[Estimate]**: a typical number. Yours may be different.
> - **[Recommendation]**: my advice, not a rule.
> - **[Check]**: true as far as I know, but version-specific. Verify it in the official docs.

### The learning path
```
Part 1  Big picture: what Keycloak is and why it exists
Part 2  Words you need first
Part 3  The problem, in your own project
Part 4  The building blocks: realm, client, user, role
Part 5  OAuth 2.0 and OpenID Connect in plain words
Part 6  The login flow, step by step (Authorization Code + PKCE)
Part 7  The token: what a JWT is and what's inside
Part 8  How the backend checks a token without calling Keycloak
Part 9  The issuer trap
Part 10 Keycloak in Docker Compose (what you already built)
Part 11 From Keycloak to Spring Boot
Part 12 Good vs bad habits, and alternatives
Part 13 From theory to your own implementation
Part 14 Hands-on exercises
        Cheat sheet · Official docs · Q&A / Knowledge check
```
Each part builds on the one before it. Don't skip ahead.

---

## Part 1: the big picture

### What is Keycloak?
**Keycloak** is a ready-made **login server**. It shows the login page, stores users and their passwords, checks them,
and hands out **tokens** that tell your apps who the user is and what they may do. It's open source and widely used in companies (probably at yours).

The general name for this kind of tool is **IAM (Identity and Access Management)** or **identity provider**.

### Why does it exist?
Because login is hard to build safely, and every app needs it. Doing it yourself means: hashing passwords correctly,
password reset emails, locking accounts after many wrong tries, two-factor login, "log in with Google", session timeouts, and much more.
One small mistake is a security hole. Keycloak has all of that built and tested.

### What problem does it solve?
| Without Keycloak | With Keycloak |
|---|---|
| Each app has its own users table and login code | One place for users. All apps trust it |
| Your backend stores password hashes | Your backend **never sees a password** |
| Log in again for every app | **SSO (single sign-on)**: log in once, use the customer app and the admin app |
| Adding two-factor login = weeks of work | A setting |

### When should you use it, and when not?
| Use Keycloak when… | Keycloak is the wrong tool when… |
|---|---|
| Several apps share the same users, or you need SSO, roles, two-factor login | A tiny app where a hosted service (Auth0, Cognito, Firebase Auth) costs less effort than running a server |
| You want to own your user data and run it yourself (common in banks and payments) | Service-to-service calls only, with no humans. Simpler options exist (though Keycloak can do it too) |
| The company requires it (like the ThouPay tech stack) | Nobody can run it: it's a server you patch, back up and monitor. If it's down, **nobody can log in** |

### An analogy: the hotel reception 🏨 (from the overview)
- The guest shows a passport at reception (username + password on Keycloak's login page).
- Reception gives a **key card** (the token) that says "room 204, valid until 11:00".
- Each door **reads the card by itself**. It doesn't phone reception every time (the backend checks the token locally, Part 8).
- The card is **hard to fake** because it has a special stamp that only reception can make (the **signature**, Part 7).
- When the card expires, the guest goes back to reception for a new one (the **refresh token**).

---

## Part 2: words you need first

| Word | Plain meaning |
|---|---|
| **Authentication** | Proving **who** you are ("I'm Alice, here's my password") |
| **Authorization** | Deciding **what** you may do ("Alice may see her wallet, not the admin pages") |
| **Identity provider** | The server that does authentication and hands out tokens. Here: Keycloak |
| **Token** | A string the app gets after login and sends with every request, like a key card |
| **Redirect** | The server tells the browser "go to this other URL now". Login uses several of these |
| **HTTP header** | Extra information sent with a request. Tokens go in the `Authorization` header |
| **Bearer token** | "Whoever holds (bears) this token is let in", sent as `Authorization: Bearer <token>`. Like cash: whoever has it can use it |
| **Signature** | A stamp computed from the token's content with a **private key**. Anyone with the matching **public key** can check it, but only the private key's owner can make it |
| **Private key / public key** | A matched pair. The private key signs (kept secret by Keycloak). The public key verifies (shared with everyone) |
| **Base64url** | A way to write any data with only letters, digits, `-` and `_`. It's **not** encryption: anyone can decode it |
| **Claim** | One piece of information inside a token, like `"preferred_username": "alice"` |

If one of these words is still unclear, stop and ask before reading on.

---

## Part 3: the problem, in your own project

> **Link to Part 1:** login is hard and every app needs it. Here's what ThouPay needs.

ThouPay has two web apps and one API:
```
Customer web app (React)  ──┐
                            ├──► ThouPay API (your Spring Boot backend)
Admin back office (React) ──┘
```
The API must answer, on **every** request:
1. Is this a real, logged-in user? (authentication)
2. Is this user a customer or an admin, and may they do this? (authorization)

WAL-0.5's goal: "Keycloak issues tokens, the API validates them and maps their roles, and both web apps can log in."
By the end of this note, you'll understand every word of that sentence.

---

## Part 4: the building blocks, realm, client, user, role

> **Link to Part 3:** the API needs to know who the user is and what they may do. Keycloak organises that with four building blocks.

### Realm = a separate world
A **realm** is a fully separate space with its own users, apps, roles, login settings and signing keys. Users in realm A don't exist in realm B.

[Fact] Keycloak always has a realm called **`master`**. It's for **administering Keycloak itself** (your `KC_USER` admin lives there).
[Recommendation, and Keycloak's own docs] don't put your app's users in `master`. Create your own. WAL-0.5 asks for a realm called `thoupay`.

### Client = an app that uses Keycloak
A **client** is an application registered in a realm, so Keycloak knows it and trusts it. It has a **client ID** like `thoupay-web`.

| Client type | Can it keep a secret? | Example |
|---|---|---|
| **Public** | No. Its code runs in the user's browser, so anyone can read it | Your React apps |
| **Confidential** | Yes. It runs on a server and has a **client secret** | A backend that logs in as itself (service to service) |

**Common mistake:** putting a client secret into the React app. Anyone can open DevTools and read it. A browser app is always a public client.

### User and role
- A **user** is a person with a username, password and attributes (email, name).
- A **role** is a label for "what you may do", like `customer` or `admin`. You give roles to users.
  - **Realm roles** belong to the whole realm.
  - **Client roles** belong to one client.
- **Groups** let you give roles to many users at once (for example a group `support-team`).

```
Realm "thoupay"
├── Clients:  thoupay-web (public), thoupay-admin (public)
├── Roles:    customer, admin
└── Users:    alice  → role customer
              bob    → role admin
```

---

## Part 5: OAuth 2.0 and OpenID Connect in plain words

> **Link to Part 4:** you have users, clients and roles. Now the apps need a standard way to ask Keycloak for tokens. That standard is OAuth 2.0 + OpenID Connect.

Keycloak doesn't invent its own login protocol. It speaks open standards, so any library (Spring Security, a React library) can talk to it.

| Standard | What it adds | Main token |
|---|---|---|
| **OAuth 2.0** | A standard way for an app to get an **access token** to call an API. Originally about **authorization** ("this app may call that API") | **Access token**: sent to the API |
| **OpenID Connect (OIDC)** | A layer on top of OAuth 2.0 that adds **who the user is** (authentication) | **ID token**: read by the front-end app to know who logged in |

You'll also see a third token:
- **Refresh token**: used by the app to get a new access token when the old one expires, without asking the user to log in again.

| Token | Who reads it | Lifetime |
|---|---|---|
| Access token | Your **API** | Short. [Fact] Keycloak's default is 5 minutes |
| ID token | The **front-end app** | Short |
| Refresh token | Only sent back to **Keycloak** | Longer, tied to the login session |

**Rule:** the API accepts **access tokens**, not ID tokens. They are meant for different readers.

A **flow** (or "grant type") is one recipe for getting tokens. The main ones:
| Flow | For | ThouPay |
|---|---|---|
| **Authorization Code + PKCE** | Humans logging in through a browser | Both React apps (Part 6) |
| **Client credentials** | A program logging in as **itself**, no human | Later, maybe, for service-to-service calls |
| **Password** ("direct access grant") | The app collects the password itself and sends it to Keycloak | [Fact] Deprecated by OAuth 2.1 guidance. Only for quick tests, like exercise 2 below |

---

## Part 6: the login flow, step by step (Authorization Code + PKCE)

> **Link to Part 5:** the browser apps use the Authorization Code flow with PKCE. Here is every step, in order. I build this part in the frontend, but you must understand it to debug it.

**PKCE** (Proof Key for Code Exchange, said "pixie") is a small extra check that stops a stolen login code from being used by someone else.

```
WHO              WHAT HAPPENS
───              ────────────
User         1.  Clicks "Log in" in the React app                                        ← START
React app    2.  Makes a random secret (code_verifier) and keeps it in sessionStorage
                 (the redirect wipes JS memory). Computes its SHA-256 hash (code_challenge)
React app    3.  REDIRECTS the browser to Keycloak's login page, with:
                 client_id=thoupay-web, redirect_uri=<back to the app>, code_challenge
Keycloak     4.  Shows its login page. The user types username + password HERE, on Keycloak,
                 never into the React app
Keycloak     5.  Checks the password. OK → REDIRECTS the browser back to the app with a
                 one-time CODE in the URL (the code is not a token yet)
React app    6.  Sends the code + the original code_verifier to Keycloak's token endpoint
Keycloak     7.  Checks: does the code_verifier match the code_challenge from step 3?
                 Yes → returns access token + ID token + refresh token
React app    8.  Calls the API:  GET /api/v1/me   Authorization: Bearer <access token>
API          9.  Checks the token (Part 8). Valid → 200 with Alice's data              ← END
```

Why so many steps?
- **Step 4:** the password only ever goes to Keycloak. Your React app and your API never see it.
- **Step 5:** the code travels in the URL, where it could leak (browser history, logs). That's why it's not the token itself, and only works once.
- **Step 7, PKCE:** a stolen code is useless without the `code_verifier`, which never travels in the URL. Keycloak hashes it and compares the result with the saved `code_challenge`. Picture it: `diagram/2-pkce/pkce-verifier-challenge.puml`.

---

## Part 7: the token, what a JWT is and what's inside

> **Link to Part 6:** at step 7 the app gets an access token. Keycloak's access tokens are JWTs. Here's what one really is.

A **JWT (JSON Web Token, said "jot")** is three base64url parts joined with dots:
```
eyJhbGciOiJSUzI1NiIs...   .   eyJleHAiOjE3OTk5OTk5OTks...   .   kF3x9Q...
       HEADER                          PAYLOAD                        SIGNATURE
 "how it's signed"              "the claims about the user"     "the stamp"
```

Decoded, the header and payload look like this (an example, shortened):
```json
// HEADER
{ "alg": "RS256", "kid": "x7Fk...", "typ": "JWT" }

// PAYLOAD
{
  "iss": "http://localhost:8000/realms/thoupay",   // who issued it (Part 9!)
  "sub": "3f1c9a52-...",                           // the user's unique, permanent ID
  "exp": 1799999999,                               // expires at (seconds since 1970)
  "iat": 1799999699,                               // issued at
  "azp": "thoupay-web",                            // which client asked for it
  "preferred_username": "alice",
  "realm_access": { "roles": ["customer"] },       // Keycloak puts realm roles here
  "scope": "openid profile email"
}
```

The claims you must know:
| Claim | Meaning | Why the API cares |
|---|---|---|
| `iss` | Issuer: the URL of the realm that made it | The API only trusts **its** issuer |
| `sub` | Subject: the user's permanent ID | Use this to link the user to their wallet, **not** the username (usernames can change) |
| `exp` | Expiry time | An expired token must be rejected |
| `realm_access.roles` | Keycloak's realm roles | Customer or admin? (Part 11) |

### The most important fact about JWTs
[Fact] The payload is **only base64url-encoded, not encrypted**. Anyone who has the token can read every claim.
The signature stops people from **changing** it, not from **reading** it.

**Consequence:** never put secrets or sensitive personal data in a token. And a token in a log file is a working key until it expires, so don't log tokens.

---

## Part 8: how the backend checks a token without calling Keycloak

> **Link to Part 7:** the token has a signature. Here's how the API uses it to trust the token on its own, in microseconds.

### Signing (in Keycloak)
[Fact] Each realm has a **private key**. When Keycloak creates a token, it computes the signature from the header + payload using that private key (`RS256` by default).

### Checking (in your API)
[Fact] Keycloak publishes the matching **public keys** at a fixed URL, the **JWKS (JSON Web Key Set)** endpoint:
`http://<keycloak>/realms/thoupay/protocol/openid-connect/certs`

```
WHO           WHAT HAPPENS
───           ────────────
API       1.  At first use: downloads Keycloak's discovery document:          ← START
              /realms/thoupay/.well-known/openid-configuration
              It lists the issuer and the JWKS URL
API       2.  Downloads the public keys from the JWKS URL, and caches them
              … then on EVERY request …
API       3.  Splits the token, reads "kid" (key ID) from the header
API       4.  Recomputes the signature check with the cached public key for that kid
              Doesn't match → 401 (someone changed the token, or it's not from our Keycloak)
API       5.  Checks exp: expired → 401
API       6.  Checks iss: not exactly our issuer → 401
API       7.  All good → the request goes to your controller, with the user's claims  ← END
```

Keycloak is **not** called in steps 3–7. That's why it scales, and why your API keeps working for a while even if Keycloak is briefly down.

### The trade-off this creates
Because nobody asks Keycloak, a token **can't be cancelled** before it expires. If a user logs out, or an admin disables them, their access token still works until `exp`.
That's why access tokens are short (5 minutes by default). Short = a stolen or outdated token stops working soon.

---

## Part 9: the issuer trap

> **Link to Part 8, step 6:** the API compares the token's `iss` with the issuer it was configured with, **as an exact string**. This causes the most famous Keycloak bug.

[Fact] Keycloak builds the `iss` value from the **URL used to reach it**, unless you configure a fixed hostname (the `KC_HOSTNAME` setting).

So the same Keycloak can produce different issuers:
```
Browser reaches Keycloak at   http://localhost:8000   → iss = http://localhost:8000/realms/thoupay
Something reaches it at       http://keycloak:8080    → iss = http://keycloak:8080/realms/thoupay
```
If the token was made with one and the API expects the other, the API returns **401 with a perfectly valid token**. The strings don't match, so the token is rejected.

**Think about your own setup:** the app runs on the host from IntelliJ (your WAL-0.3 decision), and Keycloak is published on port **8000**.
Which URL does the browser use? Which does the app use? Do they match today? When does that change (hint: the app in a container, or in Kubernetes)?
WAL-0.5 design Q1 asks you exactly this. (Its text still says `localhost:8080`. Your Keycloak is now on `8000`, so read it with that in mind.)

---

## Part 10: Keycloak in Docker Compose (what you already built)

> **Link to Parts 4–9:** that was the theory. Here is what each line in your WAL-0.3 Compose service actually does.

| Your setting | What it does |
|---|---|
| `start-dev` | [Fact] Development mode: plain HTTP allowed, no strict hostname, caches and themes not cached. **Not for production** |
| `KC_DB: postgres` + `KC_DB_URL` … `thoupay_auth` | Keycloak stores realms, users, clients, keys in Postgres instead of its built-in dev database |
| `KC_BOOTSTRAP_ADMIN_USERNAME/PASSWORD` | [Fact] Creates a **temporary** admin in `master` on the first start. Keycloak warns you to replace it with a permanent admin |
| `KC_HEALTH_ENABLED: true` | [Fact] Turns on `/health/live`, `/health/ready`, `/health/started` on the **management port 9000**, not 8080 |
| Port `8000:8080` | Laptop port 8000 → container port 8080 (your choice, because the app uses 8080) |

### Dev mode vs production mode
| | `start-dev` | `start` |
|---|---|---|
| HTTPS | Not required | [Fact] Required, or you configure it behind a proxy that does HTTPS |
| Hostname | Taken from each request | [Fact] Must be configured (this fixes the issuer trap, Part 9) |
| Startup | Slower, builds on every start | Can be pre-built ("optimized") for fast starts |
| Use for | Your laptop | Any shared environment |

### Where realm settings come from (WAL-0.5)
WAL-0 has a rule: "if you clicked it, it isn't done". The Admin Console is great for **learning**, but the `thoupay` realm must come from a file in Git.
[Fact] Keycloak can **import realm files** at startup (`--import-realm`, reading JSON files from `/opt/keycloak/data/import`).
[Check] If the realm already exists, the import skips it rather than overwriting it. Read the import docs before you rely on it to apply changes.

---

## Part 11: from Keycloak to Spring Boot

> **Link to Part 8:** the API must download the keys, check the signature, `exp` and `iss`. Spring Security does all of it for you, with one setting.

[Fact] With `spring-boot-starter-oauth2-resource-server`, your API becomes a **resource server**: an API that accepts bearer tokens.

```yaml
# application.yml (example only, WAL-0.5 is yours to design)
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: http://localhost:8000/realms/thoupay
```

From that single `issuer-uri`, Spring finds the discovery document, the JWKS URL and the issuer to compare. That is Part 8, steps 1–6.

What happens on a request, and what you see:
| Request | Result |
|---|---|
| No `Authorization` header | `401 Unauthorized` |
| Valid token | Your controller runs. You can get the claims, such as `jwt.getSubject()` |
| Expired token | `401`, and the `WWW-Authenticate` response header says why |
| Token from another realm, or another issuer string | `401` |
| Valid token, but the user lacks a required role | `403 Forbidden` |

**401 vs 403:** 401 = "I don't know who you are". 403 = "I know who you are, and you're not allowed".

### The role surprise
[Fact] By default, Spring turns the token's **`scope`** claim into authorities named `SCOPE_openid`, `SCOPE_profile`, and so on.
It does **not** read Keycloak's `realm_access.roles`. So `hasRole("admin")` fails for Bob even though Keycloak gave him `admin`.

Mapping Keycloak roles to Spring authorities is **WAL-0.5's job** ("maps Keycloak roles to Spring authorities"). Search for "JwtAuthenticationConverter" to start.
Before you write code, decode a real token (exercise 3) and look at exactly where the roles are.

---

## Part 12: good vs bad habits, and alternatives

| Good habit | Why | Bad habit → consequence |
|---|---|---|
| Your own realm (`thoupay`), not `master` | `master` admins can control all of Keycloak | App users in `master` → a customer account bug becomes an admin risk |
| React apps = public clients + PKCE | Browser code can't keep secrets | A client secret in React → anyone can read it in DevTools |
| Short access tokens (minutes) | Tokens can't be cancelled (Part 8) | Access tokens valid for days → a stolen token works for days |
| Link users by `sub` | It never changes | Link by username or email → a name change breaks the link to the wallet |
| Realm in Git as an import file | Reproducible, reviewable | Clicked in the UI → after `down -v` the realm is gone and nobody remembers the settings |
| Don't log tokens | A token is a working key | Tokens in Kibana → anyone with log access can act as your users |
| One fixed hostname outside dev | `iss` is the same for everyone | Issuer differs between browser and API → 401 with a valid token |

### Alternatives
| Tool | Good for | Downside |
|---|---|---|
| **Keycloak** | Self-hosted, full control, free | You run, patch and back it up |
| **Auth0 / Okta** | Hosted, quick to start | Costs money per user. Your user data lives with them |
| **AWS Cognito, Microsoft Entra ID** | Teams already on that cloud | Tied to that cloud |
| **Spring Authorization Server** | Building your own identity server in Spring | You build and maintain much more yourself |

The concepts (realm or tenant, client, user, role, flows, JWT, issuer, JWKS) are **the same in all of them**. Only the screens differ.

---

## Part 13: from theory to your own implementation

> **Link to Parts 4–12:** here's where Keycloak lives in ThouPay, and how I'd approach WAL-0.5. It's a process, not the solution.

### Where Keycloak lives in ThouPay
```
thoupay-wallet/
├── infra/compose/
│   ├── docker-compose.yaml        ← WAL-0.3 ✅ the keycloak service
│   └── keycloak/import/…          ← WAL-0.5: the realm file (realm, clients, roles, test users) [your choice of folder]
├── backend/
│   ├── build.gradle               ← WAL-0.5: oauth2-resource-server starter
│   ├── application.yml            ← WAL-0.5: issuer-uri
│   └── …/SecurityConfig.java      ← WAL-0.5: which URLs need a token, role mapping
└── frontend/                      ← Claude: login with Authorization Code + PKCE
```

### How I'd approach it myself
1. **Play in a throw-away realm first** (exercises below). Get a token, decode it, find the roles. Clicking is fine **for learning**.
2. **Write down what you clicked**, then export the realm and turn it into the import file. That's how you move from "clicked" to "done".
3. **Backend: start with authentication only.** One endpoint, `issuer-uri`, no roles yet. Prove: no token → 401, valid token → 200, expired token → 401.
4. **Then roles.** Decode a token, map `realm_access.roles`, prove: customer → 403 on an admin endpoint, admin → 200.
5. **Then the issuer question** (Part 9) for each place the app can run.
6. **Collect proof per AC** as you go: curl commands with their status codes.

---

## Part 14: hands-on exercises (40 min), learn by breaking it 🛠️

Use your running Keycloak at http://localhost:8000, in a realm called **`play`** that you delete afterwards. Before each exercise, **write down what you expect**.

1. **Building blocks (10 min):** log in to the Admin Console with your `KC_USER`. Create realm `play`. Create a client `play-cli`: client authentication **off** (public), and tick **Direct access grants** (only for this test).
   Create a realm role `customer` and a user `alice`. Give her an email, first name and last name. On the Credentials tab, set a password with **Temporary: off**. Give her the `customer` role.
   [Check] Recent Keycloak versions refuse to log a user in until those profile fields are filled ("Account is not fully set up").
2. **Get a token (5 min):** using the password flow, which is fine for a test only (Part 5):
   ```bash
   curl -s -X POST http://localhost:8000/realms/play/protocol/openid-connect/token \
     -d grant_type=password -d client_id=play-cli -d username=alice -d password=<her password>
   ```
   Expected: JSON with `access_token`, `expires_in: 300`, `refresh_token`. What does 300 mean? (Part 5.)
3. **Read the token (10 min):** copy the middle part of the `access_token` (between the two dots) and decode it locally:
   ```bash
   echo '<middle part>' | tr '_-' '/+' | base64 -d 2>/dev/null; echo
   ```
   (It may complain about missing `=` padding at the end. The JSON is still readable.)
   Find `iss`, `sub`, `exp` and `realm_access.roles`. Don't paste real tokens into websites. A token is a key.
4. **The public keys (5 min):** open http://localhost:8000/realms/play/.well-known/openid-configuration and find `issuer` and `jwks_uri`. Open the `jwks_uri`. Find the `kid` that matches your token's header.
5. **The issuer trap, live (10 min):** get a token through `http://127.0.0.1:8000` instead of `localhost:8000`, decode it, and compare the `iss`. Same Keycloak, different issuer. Which one would your API accept? (Part 9.)

Clean up: delete realm `play` in the Admin Console.

---

## Cheat sheet

```
Keycloak = a login server: users, passwords, login page, tokens. Your API never sees passwords.
REALM = a separate world (own users, clients, roles, keys). Don't use "master" for app users.
CLIENT = an app registered in a realm. Browser app = PUBLIC (no secret) + PKCE.
ROLE = what a user may do. Keycloak puts realm roles in realm_access.roles.
OAuth 2.0 → access token (for the API). OIDC adds the ID token (for the front-end). Refresh token → new access tokens.
Browser login = Authorization Code + PKCE. The password only ever goes to Keycloak.
JWT = header.payload.signature, base64url → READABLE by anyone, but can't be CHANGED without breaking the signature.
API checks locally: public keys from JWKS (cached) → signature → exp → iss. No call to Keycloak per request.
Tokens can't be cancelled early → keep access tokens short (default 5 min).
iss must match EXACTLY. It comes from the URL used to reach Keycloak unless the hostname is fixed.
Spring: oauth2-resource-server + issuer-uri. 401 = who are you? 403 = not allowed. Roles need your own mapping.
```

## Official docs (to check details yourself)
**[Check]** Doc pages move sometimes. If a link is broken, search the page title on keycloak.org.
- Keycloak docs home: https://www.keycloak.org/documentation
- Server Administration Guide (realms, clients, users, roles): search "Keycloak Server Administration Guide"
- Running in a container: https://www.keycloak.org/server/containers
- Hostname configuration (the issuer trap): https://www.keycloak.org/server/hostname
- Health checks: https://www.keycloak.org/observability/health
- Importing and exporting realms: https://www.keycloak.org/server/importExport
- Spring Security, OAuth 2.0 Resource Server (JWT): search "Spring Security OAuth 2.0 Resource Server JWT"
- OAuth 2.0 for browser-based apps (why PKCE, why no password flow): search "OAuth 2.0 for Browser-Based Applications"

---

## Q&A / Knowledge check

Try to answer each one out loud **before** opening it. The questions start basic and become practical.

### Basic: do you understand the idea?

<details><summary>1. What's the difference between authentication and authorization? Which status code goes with each?</summary>

**Answer:** authentication = proving who you are. Authorization = deciding what you may do. Failed authentication → `401`. Authenticated but not allowed → `403`.
**Why:** the API must first know who you are before it can decide what you may do.
**Common wrong answer:** "401 means not allowed." The name "Unauthorized" is confusing, but 401 really means "not authenticated".
</details>

<details><summary>2. What is a realm, and why shouldn't ThouPay's users live in <code>master</code>?</summary>

**Answer:** a realm is a separate world with its own users, clients, roles and keys. `master` is for administering Keycloak itself, so mixing app users into it brings customers close to admin power.
**Why:** separation limits the damage of a mistake.
</details>

<details><summary>3. Why is your React app a public client, and why does that mean no client secret?</summary>

**Answer:** its code runs in the user's browser, where anyone can read it. A secret placed there is no longer a secret.
**Why:** that's why browser apps use PKCE: a fresh random value for each login instead of a fixed secret.
**Common wrong answer:** "Hide the secret in an environment variable at build time." Vite bakes it into the JavaScript bundle, so it's still readable.
</details>

<details><summary>4. Which token does the API accept: access, ID or refresh?</summary>

**Answer:** the access token.
**Why:** the ID token is for the front-end ("who logged in"), and the refresh token is only for getting new tokens from Keycloak.
</details>

### How it works inside

<details><summary>5. A JWT's payload can be read by anyone. Then why can't a user change their role from <code>customer</code> to <code>admin</code>?</summary>

**Answer:** the signature is computed from the header and payload with Keycloak's private key. Change one character and the signature no longer matches, so the API rejects the token. The user can't make a new signature without the private key.
**Why:** signing protects against **changes**, not **reading**.
**Common wrong answer:** "Because the token is encrypted." It's not. It's only base64url-encoded.
</details>

<details><summary>6. Your API handles 1,000 requests per second. Does it call Keycloak 1,000 times per second?</summary>

**Answer:** no. It downloads the public keys once (and refreshes them sometimes), then checks each token's signature, `exp` and `iss` locally.
**Why:** that's the point of signed tokens. Keycloak isn't on the hot path of every request.
</details>

<details><summary>7. An admin disables Alice's account. She keeps using the app for a few more minutes. Bug?</summary>

**Answer:** expected behaviour. Her access token is still valid until `exp`, and the API doesn't ask Keycloak. When she needs a new token, the refresh fails and she's out.
**Why:** tokens checked locally can't be cancelled early. That's the trade-off for speed, and why access tokens are short.
**Common wrong answer:** "Make tokens valid for a day to save refreshes." Then a disabled or stolen account keeps working for a day.
</details>

<details><summary>8. Why does the login flow give the app a one-time code first, instead of the token directly?</summary>

**Answer:** the code travels in a URL, where it can leak (history, logs). It's short-lived, works once, and with PKCE it's useless without the `code_verifier` that never left the app.
**Why:** the real tokens never appear in a URL.
</details>

### Practical: making decisions

<details><summary>9. Bob has the <code>admin</code> role in Keycloak, but <code>hasRole("admin")</code> returns 403 for him. The token is valid. Why?</summary>

**Answer:** Spring's default converter only reads the `scope` claim (into `SCOPE_…` authorities). Keycloak puts roles in `realm_access.roles`, which Spring ignores until you map it.
**Why:** Spring follows the OAuth standard. Where roles go in a token is Keycloak-specific.
**Common wrong answer:** "Bob's token is wrong, give him the role again." Decode the token first. The role is probably right there.
</details>

<details><summary>10. Should you link a wallet to the user's <code>preferred_username</code>, <code>email</code> or <code>sub</code>? Why?</summary>

**Answer:** `sub`. It's the user's permanent ID in that realm.
**Why:** usernames and emails can change. If they do, a wallet linked to the old value is lost, or worse, taken over by a new user with that name.
</details>

### Real scenarios

<details><summary>11. The front-end gets a token, but every API call returns 401. The token decodes fine and isn't expired. What do you check first?</summary>

**Answer:** compare the token's `iss` with the API's `issuer-uri`, character by character (host, port, `http` vs `https`, `localhost` vs `127.0.0.1`).
**Why:** the issuer check is an exact string match, and Keycloak's `iss` depends on the URL used to reach it (Part 9).
**Common wrong answer:** "Turn off issuer validation." It hides the real problem (the API and the browser reach Keycloak by different URLs) and removes a check that protects you, for example against tokens from the wrong environment.
</details>

<details><summary>12. After <code>docker compose down -v</code>, your <code>thoupay</code> realm is gone. What should have prevented the pain?</summary>

**Answer:** the realm should be in Git as an import file, loaded automatically at startup. Then `down -v` + `up` brings it back.
**Why:** WAL-0's rule: if you clicked it, it isn't done.
</details>

<details><summary>13. A teammate logs every incoming <code>Authorization</code> header "to debug auth problems". What's the senior response?</summary>

**Answer:** stop it. Log the decoded, non-sensitive facts instead (for example `sub`, `azp`, the reason for a 401), never the token.
**Why:** a bearer token is a working key until it expires. Anyone who can read the logs (Kibana) could act as that user.
</details>
