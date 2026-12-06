# Frontend login with Keycloak, for a backend tech lead 🧭

> **For:** you as a tech lead with a frontend team. You don't write the React code. You **decide**, **explain** and **review**.
> **Goal:** after this note you can say to a frontend developer "do it this way, and here's why", and you can spot a bad frontend auth PR.
> **Example code:** ThouPay's own frontend (WAL-0.5, PR #19). Every idea points to a real file.
> **Time:** about 45 minutes, plus 15 minutes for the hands-on part.
>
> **Tags used in this note**
> - **[Fact]**: documented behaviour you can rely on.
> - **[Recommendation]**: my advice as your tech lead, not a law.
> - **[ThouPay]**: what we decided in this project (with the decision number).

### The learning path
```
Part 1  Big picture: what the frontend does in a login, and what it must NOT do
Part 2  Words you need first
Part 3  The login, step by step (who does what)
Part 4  After login: calling the API, getting a new token, logging out
Part 5  The decisions a tech lead owns
Part 6  What to tell your frontend team (kickoff)
Part 7  Reviewing a frontend auth PR: questions and red flags
Part 8  Where all of this is in ThouPay
Part 9  Hands-on: watch a real login in the browser
        Cheat sheet · Q&A / Knowledge check
```

---

## Part 1: the big picture

### What does the frontend do in a login?
Less than most people think. In a good setup, the frontend (the React app in the browser) does only four things:

1. **Sends the user to Keycloak** to log in.
2. **Collects the tokens** when Keycloak sends the user back.
3. **Attaches the access token** to every API call.
4. **Gets a new token** before the old one expires, and **sends the user to Keycloak again** to log out.

### What must the frontend NOT do?
- It must **not show its own username/password form**. The password is typed only on Keycloak's page.
- It must **not decide who is allowed to do what**. It may hide a button, but the API decides.
- It must **not hold any secret**. Everything in a browser app can be read by anyone (open DevTools → Sources).

### Why does it work like this?
Because the browser is the least safe place in the whole system:
the user controls it, browser extensions can read pages, and one XSS bug (an attacker's script running inside your page) can read everything the page can read.
So the design keeps the dangerous things (passwords, secrets, final permission checks) **out of the browser**.

### Why should a backend lead care?
Because when frontend auth is wrong, the bugs look like **backend** bugs: random 401s, "CORS errors", users logged out every 5 minutes,
users who are "logged out" but still get in. If you understand the frontend side, you find the real cause in minutes instead of days.

---

## Part 2: words you need first

| Word | Plain meaning |
|---|---|
| **OIDC (OpenID Connect)** | The standard login protocol on top of OAuth2. Keycloak speaks it, and so do Auth0, Okta, Azure AD. If you know it for Keycloak, you know it for all of them |
| **Client** | An app registered in Keycloak. ThouPay has `thoupay-customer-web`, `thoupay-admin-web`, `thoupay-swagger` (browser apps) and `thoupay-api` |
| **Public client** | A client that **can't keep a secret** (every browser app). It has no client secret. That's normal, not a weakness. PKCE protects it instead |
| **Authorization Code flow** | The login flow where Keycloak sends back a short-lived **code**, and the app swaps it for tokens |
| **PKCE** | "Proof Key for Code Exchange". The app makes a random **verifier**, sends only its hash (the **challenge**) at the start, and the verifier at the end. A stolen code is useless without the verifier. Details: `diagram/2-pkce/` |
| **Access token** | The JWT token the API checks. Short-lived (ours: 5 minutes) |
| **Refresh token** | A longer-lived token that only Keycloak accepts. The app uses it to get a new access token without asking for the password |
| **ID token** | A JWT token **for the app**, saying who logged in (name, username). The app uses it for display and for logout. It is **not** sent to the API |
| **Redirect URI** | Where Keycloak may send the user back after login. Must be registered on the client, or Keycloak refuses (`Invalid parameter: redirect_uri`) |
| **Web origin** | Which website may call Keycloak's token endpoint from JavaScript (CORS on Keycloak's side) |
| **SSO session** | Keycloak's own login memory: a cookie on Keycloak's domain. While it lives, a new login doesn't ask for the password again |
| **sessionStorage** | Browser storage for one tab. Survives a page reload, gone when the tab closes |

---

## Part 3: the login, step by step

```
 Browser (React app)                  Keycloak                         Spring Boot API
 ───────────────────                  ────────                         ───────────────
 START: user clicks "Log in"
 1. make random verifier,
    challenge = SHA-256(verifier),
    keep verifier in sessionStorage
 2. go to Keycloak  ───────────────►  /auth?client_id=thoupay-customer-web
                                       &redirect_uri=http://localhost:5173/
                                       &code_challenge=...&code_challenge_method=S256
                                     3. show Keycloak's login page
                                        user types the password HERE
                                     4. password OK → send the browser back
 5. arrives at  ◄────────────────────  http://localhost:5173/?code=XYZ&state=...
 6. POST /token  ─────────────────►   code=XYZ + code_verifier
                                     7. hash(verifier) == challenge? → yes
 8. receives  ◄──────────────────────  access token + refresh token + ID token
 9. remove ?code=... from the address bar
10. GET /api/v1/me  ─────────────────────────────────────────────────►  check signature, iss, exp, roles
11. show "Hello, customer"  ◄──────────────────────────────────────────  200 { sub, username, roles }
 END
```

Walk through it once more, slowly:

- **Steps 1–2:** the app leaves the page. JavaScript memory is wiped when the page leaves, which is why the verifier is kept in
  **sessionStorage** (it survives the round trip). [Fact]
- **Step 3:** the password goes **only** to Keycloak. Our app and our API never see it. This is the whole point.
- **Step 4:** Keycloak only redirects to a **registered redirect URI**. That's why our dev servers use a fixed port (`strictPort`):
  on port 5175, Keycloak refuses. [ThouPay]
- **Step 6:** this is a JavaScript call from `localhost:5173` to `localhost:8000`, a different origin.
  So Keycloak must allow that origin (**web origins** on the client). Missing → the browser blocks the response with a CORS error.
- **Step 7:** PKCE check. An attacker who stole the code in step 5 has no verifier, so the swap fails.
- **Step 9:** a code is single-use, but it shouldn't sit in the browser history either.
- **Step 10:** from here it's the backend story you already know (`diagram/1-login-story/login-pkce.puml`).

**Who writes steps 1–9?** Nobody on your team. A standard library does them. [Recommendation] Never let a team hand-write this.
In ThouPay: `oidc-client-ts` + `react-oidc-context`.

---

## Part 4: after login

### Calling the API
Every request gets one header: `Authorization: Bearer <access token>`.
Put this in **one place** (a fetch wrapper / interceptor), never in each screen. If ten screens add the header themselves,
one of them will forget, and you get a "random" 401 on one page only.

Because this call goes from `localhost:5173` to `localhost:8080` with an `Authorization` header, the browser first sends a
**preflight** (`OPTIONS`) to ask the API "may I?". That's **your** CORS config (`APP_CORS_ALLOWED_ORIGINS`). Details: `diagram/3-browser-security/preflight.puml`.

### Getting a new token (refresh)
The access token lives 5 minutes. About a minute before it expires, the library uses the **refresh token** at Keycloak's `/token`
endpoint and gets a new access token. No page change, no password. [Fact: `oidc-client-ts` `automaticSilentRenew`]

Keycloak can refuse: the user was disabled, logged out somewhere else, or the session is too old.
Then the app must send the user to the login page. **This is how a disabled user is locked out within about 5 minutes**,
even though the API never calls Keycloak per request.

### Logging out
Logging out has **two** parts, and teams often do only the first:

| Part | What it does | If you skip it |
|---|---|---|
| 1. Forget the tokens in the app | The app can't call the API anymore | n/a |
| 2. Send the browser to Keycloak's logout (`end_session_endpoint`) | Ends Keycloak's **SSO session** | The next "Log in" click logs the user straight back in **without a password**. On a shared computer, the next person is in |

Keycloak sends the user back to the app only if the client has **Valid post logout redirect URIs** set
(ours: `+` = same as the redirect URIs). Missing → logout ends on a Keycloak error page. We hit exactly this in WAL-0.5.

**What logout can't do:** an access token that was already copied stays valid until it expires (max 5 minutes here).
That's one reason access tokens are short-lived.

---

## Part 5: the decisions a tech lead owns

These are not "frontend details". Each one has a security or operations cost, so **you** decide them (or approve them), and write them down.

| Decision | Options | ThouPay | Why | What goes wrong with the bad option |
|---|---|---|---|---|
| Login flow | Auth Code + PKCE · implicit flow · password grant (own form) | **Auth Code + PKCE** (D32) | The only flow the current OAuth guidance recommends for browser apps | Implicit puts tokens in the URL. Password grant puts passwords in your code and is removed in OAuth 2.1 |
| Login page | Keycloak's page · themed Keycloak page (Keycloakify) · own form | **Keycloak's page** (D35) | Zero password code in our app | Own form = you now handle passwords, MFA, lockout yourself |
| Library | Standard OIDC library · hand-written | **`oidc-client-ts`** | Provider-neutral (not tied to Keycloak), handles PKCE, refresh, logout | Hand-written PKCE/refresh = subtle bugs, usually around expiry |
| Where tokens live | JS memory · sessionStorage · localStorage · server (BFF) | **sessionStorage now, BFF for production** (D32) | sessionStorage survives reload, dies with the tab | localStorage lives forever and is shared by all tabs; any XSS reads it. A **BFF** (Backend For Frontend) keeps tokens on the server and gives the browser only an `HttpOnly` cookie |
| Token lifetime | 1–60 min | **5 min** access token | Short = a stolen token is useless fast | Long tokens can't be taken back (the API never asks Keycloak) |
| UI role checks | Hide buttons by role · don't | **Hide, but the API decides** | Good UX, no security claim | Treating a hidden button as security: anyone can call the API with curl |
| API client | Generated from OpenAPI · hand-written | **Generated** (`npm run gen:api`) | A contract change breaks the **build**, not the user | Hand-written types drift silently from the real API |
| Config | Env per environment · hard-coded | **`VITE_*` env per app** | Same code, different Keycloak per environment | **Never** a secret in `VITE_*`: Vite copies it into the JavaScript every visitor downloads |
| Errors | Show `problem+json` · invent texts | **Show `title`/`detail`** | One source of truth for messages (D26) | Every screen invents its own error text; 401, 403 and "API down" look the same |

---

## Part 6: what to tell your frontend team (kickoff)

You can say this at the start of a project, almost word for word. [Recommendation]

> 1. "Login is **Authorization Code + PKCE** with **`oidc-client-ts`** (or `keycloak-js` if you prefer, but tell me why). No password grant, no login form in our app."
> 2. "Ask me for **one public client per app** in Keycloak. Tell me the exact URL and port of each app, so I can register the redirect URI, the web origin and the post-logout redirect."
> 3. "Tokens live in **sessionStorage** for now. Production goes through a **BFF**, so keep the token handling in **one module** that we can swap."
> 4. "Add the `Authorization` header in **one** API wrapper, not per screen. Generate the API client from our **OpenAPI** spec."
> 5. "Handle three cases on every call: **401** → log in again, **403** → 'no access' screen, **no response** → 'can't reach the API'. Show the `problem+json` `title` and `detail`."
> 6. "Hiding a button by role is fine, but it's **UX, not security**. The API checks everything again."
> 7. "Logout goes through **Keycloak's logout**, not only clearing the tokens."
> 8. "No secrets in `VITE_*` (or `REACT_APP_*`, `NEXT_PUBLIC_*`). If it's in the frontend, it's public."

And on **your** (backend) side, promise them:
- CORS allows exactly their origins (never `*` with an `Authorization` header).
- 401 and 403 are `problem+json` and **documented in the OpenAPI spec**.
- The spec's fields are marked required when they're always there (so their types aren't all `optional`).

---

## Part 7: reviewing a frontend auth PR

You don't need to read every line of React. Ask these questions and look for these red flags.

### Questions that show you know it
| Ask | Good answer | Worrying answer |
|---|---|---|
| "Where is the token stored, and what if we have an XSS bug?" | "sessionStorage / memory; XSS could still use it, that's why BFF is planned and tokens are short" | "localStorage, it's fine" |
| "What happens when the token expires in the middle of a form?" | "The library refreshes before expiry; if refresh fails we keep the form data and send the user to login" | "The user gets an error" |
| "Does logout end the Keycloak session too?" | "Yes, `signoutRedirect` goes to the end-session endpoint" | "We clear localStorage" |
| "Which redirect URIs and web origins does this need?" | Exact list per environment | "Just use `*`" |
| "What does the user see on 401 vs 403 vs API down?" | Three different screens | "An error message" |

### Red flags in the code (search for these)
| You see | Why it's bad |
|---|---|
| `grant_type=password` or an `<input type="password">` in our app | Password grant: our code touches passwords |
| `client_secret` anywhere in the frontend | A browser can't keep a secret; it's now public |
| `localStorage.setItem(...token...)` | Long-lived, shared, readable by any XSS |
| `Authorization` header added in many files | One will be forgotten; random 401s |
| Redirect URI `*` or `http://localhost:*/*` in Keycloak | Lets an attacker's site receive codes |
| `if (user.roles.includes("ADMIN"))` as the **only** check before a dangerous call | Security in the UI only |
| Decoding the JWT token in the frontend to make decisions | Fine for display; never for permission. The frontend can't verify the signature safely |

---

## Part 8: where all of this is in ThouPay

```
frontend/
├── packages/shared/src/
│   ├── auth.ts      ← Part 3: PKCE login settings (authority, client id, redirect URIs, sessionStorage, auto refresh)
│   ├── api.ts       ← Part 4: ONE place that adds "Authorization: Bearer ..." to every call
│   ├── problem.ts   ← Part 5 "Errors": problem+json → what the user sees; "Cannot reach the API"
│   ├── me.tsx       ← calls GET /api/v1/me, shows loading / error / result
│   └── shell.tsx    ← login button, logout button (goes through Keycloak), page frame
├── apps/customer-web/   ← port 5173, client thoupay-customer-web
└── apps/admin-web/      ← port 5174, client thoupay-admin-web, role check = UI hint only (see App.tsx comment)
```

Supporting pieces:
- Keycloak clients and their redirect URIs, web origins, post-logout redirects: `infra/compose/keycloak/import/thoupay-realm.json`.
- A token from the command line, same PKCE flow: `infra/compose/keycloak/get-token.sh` (runbook: "Get a token from the command line").
- 401 causes and fixes: `docs/runbooks/local-platform.md`, "API answers 401: usual causes".
- The API issues the frontend raised: `docs/backlog/.../WAL-0.5-keycloak-auth/frontend.md`.

[Recommendation] To read it, start with `auth.ts` and `api.ts` (about 60 lines together). That's 80 % of frontend auth.

---

## Part 9: hands-on (15 minutes)

You need: Compose running, the API on 8080, `npm run dev:customer` in `frontend/`.

1. Open http://localhost:5173, press **F12**, open the **Network** tab, tick **Preserve log** (keeps requests across page changes).
2. Click **Log in**. Find the request to `.../protocol/openid-connect/auth`.
   ✔ Look at its URL: you should see `code_challenge=` and `code_challenge_method=S256`, and **no** password anywhere.
3. Log in as `merchant` / `merchant-local`. Find the request to `.../token`.
   ✔ Its form data has `code_verifier=`. Its response has `access_token`, `refresh_token`, `id_token`.
4. Find `GET /api/v1/me`. Look at the request headers.
   ✔ `Authorization: Bearer eyJ...`. Just before it, an `OPTIONS` request (the CORS preflight).
5. Open **Application → Session storage → http://localhost:5173**.
   ✔ One `oidc.user:...` entry holds the tokens. Close the tab, open a new one: the entry is gone. Click Log in: no password asked (Keycloak's SSO session).
6. Click **Log out**. Find the request to `.../logout`. Then click Log in again.
   ✔ Now Keycloak **does** ask for the password: the SSO session really ended.
7. Wait 5 minutes on the page with Network open.
   ✔ A new `POST .../token` with `grant_type=refresh_token` appears by itself.

If step 6 logs you in without a password, logout only cleared the app's tokens. That's the Part 4 bug.

---

## Cheat sheet

```
LOGIN      browser → Keycloak page (password only there) → back with ?code → code + verifier → tokens
CALL API   one wrapper adds "Authorization: Bearer <access token>"; CORS preflight first
REFRESH    before exp: refresh token → Keycloak /token → new access token (Keycloak can say no → login again)
LOGOUT     clear tokens AND go to Keycloak end-session (else SSO logs you straight back in)
KEYCLOAK   per app: public client, PKCE S256, redirect URI, web origin, post-logout redirect "+"
NEVER      own password form · client secret in frontend · localStorage tokens · security by hidden buttons · secrets in VITE_*
ERRORS     401 → login · 403 → no access · no response → API down / CORS
```

---

## Q&A / Knowledge check

**Q1. A frontend developer says: "Keycloak's page looks ugly, I'll build a nice login form in React and send the password to Keycloak's token endpoint." What do you answer?**
No. That's the password grant: our code would touch passwords, we'd have to handle MFA and lockout ourselves, and OAuth 2.1 removes that grant.
If the look matters, theme Keycloak's own page (Keycloakify, D35).
*Common wrong answer:* "Fine, as long as it's over HTTPS." HTTPS protects the wire, not the fact that our JavaScript now holds the password (any XSS can read it).

**Q2. Why does a browser app have no client secret, and is that a security hole?**
Everything shipped to a browser can be read with DevTools, so a "secret" there isn't secret. It's not a hole because PKCE replaces it:
only the app that started the login has the verifier.
*Common wrong answer:* "Put the secret in an env variable." Vite copies `VITE_*` values into the downloaded JavaScript.

**Q3. Users complain: "I log in, and after exactly 5 minutes every page shows an error." Backend logs show 401 `Jwt expired`. Where's the bug?**
In the frontend's refresh: the access token expires (5 min) and no new one is fetched (auto renew off, refresh token not issued, or the refresh call blocked by CORS on Keycloak).
*Common wrong answer:* "Make the access token live 8 hours." That hides the bug and makes stolen tokens dangerous for 8 hours.

**Q4. A user clicks "Log out", then "Log in", and is logged in without typing a password. Bug or not?**
Bug (on a shared computer, a serious one): logout only cleared the app's tokens. Keycloak's SSO session is still alive. Logout must go to Keycloak's end-session endpoint.
*Common wrong answer:* "That's 'remember me', it's a feature." Remember-me is a choice the user makes, not what logout does.

**Q5. The admin app hides the "Freeze wallet" button for non-admins. Is the feature secure?**
Only if the API also checks the role (here: `/api/v1/admin/**` needs `OPS_ADMIN`, else 403). The hidden button is UX.
*Common wrong answer:* "Yes, users can't see the button." Anyone can call the API with curl and a valid token.

**Q6. The browser console says "blocked by CORS policy" on `GET /api/v1/me`. The frontend team says "the backend is broken". What do you check first?**
Whether the app's exact origin (scheme + host + port, e.g. `http://localhost:5173`) is in `APP_CORS_ALLOWED_ORIGINS`, and whether the
preflight `OPTIONS` allows the `Authorization` header. If the error is on the `/token` call instead, it's Keycloak's **web origins**, not our API.
*Common wrong answer:* "Allow `*`." With an `Authorization` header that's the wrong fix, and it opens the API to every website.

**Q7. Where should the access token live in production for a wallet app, and why not just sessionStorage?**
On the server, behind a BFF: the browser holds only an `HttpOnly` session cookie that JavaScript can't read, so an XSS bug has no token to steal (D32).
sessionStorage is OK for local dev and the WAL-0.5 stage, but any script on the page can read it.
*Common wrong answer:* "In a cookie set by JavaScript." A cookie JavaScript can write is a cookie JavaScript (and XSS) can read; it must be `HttpOnly`, set by a server.

**Q8. A frontend dev wants to decode the JWT token in React and skip calling `/me`. OK?**
For **display** (show the username), it's acceptable. For **decisions** (what the user may do), no: the frontend can't verify the signature safely,
and the API's view (the allow-listed roles from WAL-0.5 design section 3) may differ from the raw token (it drops `offline_access` etc.).
*Common wrong answer:* "No, decoding a JWT token is a security risk." Decoding is harmless (it's just base64); *trusting* it for permissions is the problem.
