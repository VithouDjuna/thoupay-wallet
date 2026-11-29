# Vault, explained from zero 🔐

> **For:** WAL-0.3 (adding Vault to Compose) and [WAL-0.4](../../backlog/E0-platform/WAL-0-platform-skeleton/WAL-0.4-vault-secrets-health/ticket.md) (the app reads its DB password from Vault).
> Read the [overview](README.md) first.
> **Goal:** understand how Vault works inside, so you can build and design it yourself.
> This note does **not** make your WAL-0.4 decisions (auth method, secret paths, fail fast or retry).
> **Time:** about 1.5 h, including the exercises in Part 11.
>
> **Tags used in this note**
> - **[Fact]**: documented behaviour you can rely on.
> - **[Estimate]**: a typical number. Yours may be different.
> - **[Recommendation]**: my advice, not a rule.
> - **[Check]**: true as far as I know, but version-specific. Verify it in the official docs.

### The learning path
```
Part 1  Big picture: what Vault is and why it exists
Part 2  Words you need first
Part 3  The problem, in your own project
Part 4  The safe and its key: sealed and unsealed
Part 5  Init and unseal, step by step
Part 6  Getting in: tokens and auth methods
Part 7  What you may touch: policies
Part 8  Where secrets live: secrets engines and the KV store
Part 9  Dev mode vs normal mode (your WAL-0.3 decision)
Part 10 Vault in Docker Compose
Part 11 From Vault to Spring Boot
Part 12 Good vs bad Vault habits, and alternatives
Part 13 From theory to your own implementation
Part 14 Hands-on exercises
        Cheat sheet · Official docs · Q&A / Knowledge check
```
Each part builds on the one before it. Don't skip ahead.

---

## Part 1: the big picture

### What is Vault?
**Vault** (by HashiCorp) is a program that **keeps secrets** for other programs. A **secret** is any value that would cause damage if a stranger saw it:
a database password, an API key for a payment provider, a private key.

Programs ask Vault for a secret. Vault checks **who is asking** and **whether they're allowed**, then hands it over, and can write down that it did.

### Why does it exist?
Because secrets end up in bad places. Without a tool for them, they get written into `application.yml`, committed to Git,
pasted into Slack, copied into five config files on five servers. Once a secret is in Git history, deleting the line doesn't remove it.

### What problem does it solve?
| Without Vault | With Vault |
|---|---|
| Passwords in config files and Git | Passwords only in Vault. Config only says *where* to find them |
| Everyone with repo access sees every password | Each app sees only the secrets its **policy** allows |
| Nobody knows who read the password | An **audit log** can record every access |
| Changing a password = edit many files, redeploy everything | Change it in one place. With dynamic secrets, Vault even changes them for you |

### When should you use it, and when not?
| Use Vault when… | Vault is the wrong tool when… |
|---|---|
| Several apps and environments need secrets, and you need control and audit | You have one tiny app and your platform already has a secret store you trust |
| You need rotation (changing passwords regularly) or short-lived passwords | Nobody on the team can run it. A badly run Vault is worse than a simple, well-run secret store: when it's down or sealed, **nothing** can start |
| The company requires it (like the ThouPay tech stack) | You want to store large files or normal config (feature flags, timeouts). That's not what it's for |

### An analogy: a bank safe-deposit room 🏦
- The room is full of locked boxes (your secrets).
- To enter, you show an ID at the door (**authentication**: "who are you?").
- Your ID only opens **your** boxes (a **policy**: "what may you touch?").
- The guard writes down every visit (the **audit log**).
- At night the whole room is locked with a big door. In the morning the managers each bring part of the code to open it (**seal / unseal**, Part 4).

---

## Part 2: words you need first

| Word | Plain meaning |
|---|---|
| **Secret** | A value that must not leak: a password, an API key |
| **Encrypt / decrypt** | Scramble data with a key so it's unreadable / unscramble it with the key. Without the key, encrypted data is useless noise |
| **Key (encryption key)** | The value used to encrypt and decrypt. Whoever has it can read the data |
| **Storage backend** | Where Vault keeps its data on disk. Vault only ever writes **encrypted** data there |
| **Token** | A string that proves who you are to Vault, like a visitor badge. You send it with every request |
| **Root token** | A token that can do **everything**. Like a master key. Used for setup only |
| **Policy** | A rule that says which paths a token may read or write |
| **Path** | The "address" of something in Vault, like a folder path: `secret/thoupay-wallet` |
| **TTL (time to live)** | How long something stays valid before it expires |
| **API (application programming interface)** | The way programs talk to Vault: HTTP requests to `http://host:8200/v1/...` |
| **CLI (command-line interface)** | The `vault` command you type in a terminal. It just sends API requests for you |

If one of these words is still unclear, stop and ask before reading on.

---

## Part 3: the problem, in your own project

> **Link to Part 1:** secrets end up in bad places. Here's where they are in ThouPay right now.

Today your passwords live in `infra/compose/.env` (ignored by Git, good) and the app reads its DB password from a local config file.
That's fine for one laptop. Now imagine ThouPay in production:

```
3 environments (dev, staging, prod) × 4 apps × 5 secrets = 60 secrets
Each one in a file on a server, or in an env var, or in a CI setting.
A developer leaves the company → which passwords did they see? → you don't know → change all 60.
```

WAL-0.4 moves the app's DB password into Vault. The ticket's AC 1 (Acceptance Criteria 1) says the password exists **only** in Vault and in the `.env` that bootstraps it.
That word **bootstrap** is the hard part, and Part 6 explains why.

---

## Part 4: the safe and its key, sealed and unsealed

> **Link to Part 2:** Vault only writes encrypted data to its storage. So where is the key? This part is the one most people never understand, and it explains your WAL-0.3 design decision.

### Vault never trusts its own disk
[Fact] Everything Vault writes to its storage backend is encrypted. If someone steals the disk (or your Docker volume), they get noise.

That creates a question: the key that decrypts the data must be somewhere. If it's on the same disk, stealing the disk steals the key too, and the encryption is pointless.

### Vault's answer: the key is not on the disk
[Fact] Vault keeps the decryption key **only in memory** while it runs. When Vault stops, the key in memory is gone.

So every time Vault starts, it has encrypted data and **no way to read it**. This state is called **sealed**.

```
Vault starts
   │
   ▼
SEALED 🔒  Vault can see its data, but can't read it.
   │       It answers almost every request with "Vault is sealed".
   │
   │  someone gives it the unseal key(s)
   ▼
UNSEALED 🔓  The key is rebuilt in memory. Vault can read and serve secrets.
   │
   │  Vault stops or restarts (or someone runs "vault operator seal")
   ▼
SEALED 🔒 again
```

### Where the unseal key comes from
[Fact] There are a few layers, but the idea is simple:
1. The data is encrypted with an **encryption key**.
2. The encryption key is itself encrypted with a **root key** (older docs call it the "master key").
3. The root key is split into several pieces, called **unseal key shares**. You need a minimum number of them (the **threshold**) to rebuild it.
   By default `vault operator init` makes **5 shares and needs 3** of them.

Why split it? So that **no single person** can open the safe. In a company, 5 managers each hold one share, and 3 must agree to unseal.
On your laptop you're the only person, so one share with a threshold of one is enough: `vault operator init -key-shares=1 -key-threshold=1`.

### The consequence you must understand
**Every restart of Vault = sealed again.** Your `docker compose down` / `up`, a laptop reboot, a crash: Vault comes back sealed, and your app can't get its DB password until someone unseals it.

That's exactly why your design has a line **"A small script unlocks Vault at start, reading the unlock key from the ignored `.env`"**. You saw the problem before you met it. 👍

**In production** people don't type unseal keys at 3 a.m. They use **auto-unseal**: Vault asks a cloud key service (AWS KMS, Azure Key Vault, Google Cloud KMS) or a hardware device to unseal it. [Fact] You don't need this locally.

---

## Part 5: init and unseal, step by step

> **Link to Part 4:** sealed and unsealed are states. Here's the exact order of events the first time you start a real (non-dev) Vault.

```
WHO        WHAT HAPPENS
───        ────────────
You    1.  Start Vault with a config file and an empty volume              ← START
Vault  2.  Not initialized: there is no root key yet. Status: "Initialized false, Sealed true"
You    3.  vault operator init -key-shares=1 -key-threshold=1
Vault  4.  Creates the root key and encryption key, writes the encrypted data to the volume.
           Prints ONCE: the unseal key share(s) + the initial ROOT TOKEN
You    5.  Save both somewhere safe (for you: the ignored .env). Vault will never show them again
You    6.  vault operator unseal <unseal key>
Vault  7.  Rebuilds the root key in memory. Status: "Sealed false"
You    8.  Log in with the root token, configure Vault (enable a secrets engine, write policies…)
           … later, after any restart …
Vault  9.  Starts SEALED (already initialized, so no init this time)
You   10.  vault operator unseal <unseal key>  (only this, never init again)           ← END
```

**Init happens once per empty volume. Unseal happens on every start.**

[Fact] If you lose the unseal key, the data in that volume can never be read again. Not by you, not by HashiCorp. That's the point of encryption.
After `down -v` the volume is gone anyway, so you run init again. Your design already says this: "Run `vault operator init` by hand … Steps go in the runbook".

### Expected output (shortened) of `vault status`
```
Key             Value
---             -----
Seal Type       shamir
Initialized     true
Sealed          false        ← the line that matters
Total Shares    1
Threshold       1
Storage Type    file
```

---

## Part 6: getting in, tokens and auth methods

> **Link to Part 5:** Vault is unsealed. Now a program wants a secret. Vault first asks: who are you?

### Tokens
[Fact] **Every** request to Vault carries a token (HTTP header `X-Vault-Token`). The token decides what the request may do (via its policies, Part 7).
A token usually has a **TTL**: after that time it stops working.

The **root token** from `init` can do anything. [Recommendation, and HashiCorp's own advice] use it to set things up, then don't give it to applications.
An app holding the root token is like a hotel cleaner carrying the master key to every room *and* the safe.

### Auth methods: how you get a token
You don't usually hand out tokens directly. You log in with an **auth method**, and Vault gives you a token with the right policies.

| Auth method | Who uses it | They prove who they are with… |
|---|---|---|
| **Token** | Setup, quick tests | A token you already have |
| **Userpass** | Humans | Username + password |
| **AppRole** | Programs (apps, CI jobs) | A `role_id` (like a username) + a `secret_id` (like a password) |
| **Kubernetes** | Apps running in Kubernetes | The pod's own Kubernetes identity, so no password needs to be stored at all |
| **OIDC / JWT** | Humans via a login provider, CI | A token from a login provider, such as Keycloak 😉 |

### The "secret zero" problem
Here's the hard part I mentioned in Part 3. To get secrets from Vault, the app needs a credential for Vault.
But that credential **is also a secret**. Where do you put *it*?

```
App needs DB password → stored in Vault ✅
App needs a Vault credential to read it → stored… where? 🤔
```

This first secret is called **secret zero**. You can't remove it, only make it smaller and safer:
- short-lived, so a stolen one soon stops working;
- allowed to read only this app's secrets (Part 7);
- or replaced by something the platform proves for you, like the Kubernetes auth method.

WAL-0.4 asks you exactly this ("Auth method: root token, app token, AppRole, and why?"). That's your decision, not mine.

---

## Part 7: what you may touch, policies

> **Link to Part 6:** a token tells Vault **who** you are. A policy tells Vault **what** that token may do.

[Fact] Vault **denies everything by default**. A policy is a list of paths and what is allowed on each:

```hcl
# Policy "thoupay-wallet-read" (an example, not your WAL-0.4 answer)
path "secret/data/thoupay-wallet" {
  capabilities = ["read"]
}
```

- `path`: which address in Vault this rule is about.
- `capabilities`: what is allowed: `create`, `read`, `update`, `patch`, `delete`, `list`, plus special ones like `sudo` and `deny`.

A token with this policy can read `secret/thoupay-wallet` and nothing else. If it tries `secret/payment-provider`, it gets `403 permission denied`.

**Common mistake:** notice the `/data/` in the path. Part 8 explains why the policy needs it even though the CLI command doesn't show it.

**Consequence of skipping policies** (giving every app the root token): one app with a bug or a bad library can read and delete every secret of every app. That turns one small leak into a company-wide incident.

---

## Part 8: where secrets live, secrets engines and the KV store

> **Link to Part 7:** policies talk about paths. What actually lives at those paths?

A **secrets engine** is a plugin mounted at a path. Each engine handles secrets in its own way:

| Engine | What it does | ThouPay |
|---|---|---|
| **KV (key/value)** | Stores values you put in, like a locked map. Version 2 keeps a history of old versions | WAL-0.4: the DB password |
| **Database** | Creates a **brand-new DB user** for each app, on demand, which expires after a TTL. These are **dynamic secrets** | Later (the tech stack mentions rotation) |
| **Transit** | Encrypts and decrypts data for you, without ever giving out the key | Maybe later, for PII (personally identifiable information) |
| **PKI** | Creates TLS certificates | Not planned |

### KV version 2, the one you'll use first
```bash
# write two values at one path
vault kv put secret/thoupay-wallet spring.datasource.username=wallet spring.datasource.password=s3cret

# read them back
vault kv get secret/thoupay-wallet
```
Expected output (shortened):
```
====== Data ======
Key                           Value
---                           -----
spring.datasource.password    s3cret
spring.datasource.username    wallet
```

### The `/data/` trap
[Fact] With KV **version 2**, the real API path has `/data/` in it: `secret/data/thoupay-wallet`.
The `vault kv` command adds it for you, so you never see it. But **policies and raw HTTP calls** use the real path.

**Consequence:** you write a policy for `secret/thoupay-wallet`, the app gets `403 permission denied`, and you lose an hour. Now you know why.

---

## Part 9: dev mode vs normal mode (your WAL-0.3 decision)

> **Link to Parts 4 and 5:** normal Vault needs init and unseal, and that's work. Dev mode skips all of it. Here's what you gain and what you lose.

### What dev mode is
[Fact] `vault server -dev` starts a Vault that is ready instantly:
- it initializes and unseals itself;
- it stores everything **in memory only**;
- it prints a root token (or uses the one you set in `VAULT_DEV_ROOT_TOKEN_ID`);
- it has no TLS (no `https`), and by default listens only on `127.0.0.1:8200`;
- it already has a KV v2 engine at `secret/`.

### Side by side
| | **Dev mode** | **Normal mode with a volume** |
|---|---|---|
| Start-up | Instant, nothing to do | Init once, unseal on every start |
| Data after a restart | **Gone** | Kept (encrypted, in the volume) |
| Config | None | A config file (storage, listener, UI) |
| Like production? | Not at all | Much closer: you meet seal/unseal, the most common Vault problem |
| Good for | A 10-minute experiment, automated tests | A local stack that must keep its data |

### Why your design chose normal mode
Your WAL-0.3 AC 3 says: `down` then `up` **keeps the data**. With dev mode, every `up` starts with an empty Vault, so AC 3 fails for Vault.
Your design says "Normal mode with a volume, not dev mode", and that is the right call for this ticket.

(I told you in chat to use dev mode. That was my mistake. Your design was right.)

**Where dev mode *is* fine:** inside a test. WAL-0.4 AC 4 uses a Testcontainers Vault, and a throw-away test Vault doesn't need to keep data.

---

## Part 10: Vault in Docker Compose

> **Link to Part 9:** you chose normal mode. Here's what that means for a container. This is background for your next step, not the finished service.

### The image
[Fact] The official image is `hashicorp/vault` on Docker Hub. Pin an exact tag, like you did for Postgres and Keycloak.
The image's start script puts `vault` in front of your command, so `command: server` runs `vault server`.

### Normal mode needs a config file
[Fact] A normal Vault server reads an HCL (HashiCorp Configuration Language) config file that says three main things:

| Part | Question it answers | Local idea |
|---|---|---|
| `storage` | Where do I keep my encrypted data? | A folder inside the container, mounted as a named volume |
| `listener "tcp"` | Which address and port do I listen on, with or without TLS? | All addresses (`0.0.0.0`), port 8200, TLS off (local only) |
| `ui` | Do I serve the web UI? | Yes, handy for learning |

[Check] The image reads config files from `/vault/config` and has a `/vault/file` folder meant for file storage. Look at the Docker Hub page to confirm the paths for your tag.

### The listen address (the question you asked in chat)
Postgres and Keycloak listen on all addresses inside their containers by default, so port mapping just works.
Vault dev mode listens only on `127.0.0.1` by default, and in normal mode **you** choose the address in the `listener` block.
If Vault listens only on `127.0.0.1`, traffic from the port mapping arrives at the container's network address and nobody answers there.
It's the same "`localhost` = this container" idea you learned with Keycloak.

### Memory locking
[Check] Vault tries to lock its memory so secrets are never swapped to disk. In a container that needs extra permission (`cap_add: IPC_LOCK`), or you can turn it off in the config (`disable_mlock = true`), which is common for local and Raft setups.
Read the Docker Hub page and the `disable_mlock` docs, then decide. Write down what you chose and why.

### Healthcheck: what does "healthy" mean for Vault?
Same lesson as Keycloak: running ≠ ready. For Vault, the question is "is it **unsealed**?", not "is the process up?".
[Fact] `vault status` returns exit code **0** when unsealed, **2** when sealed, and **1** on an error.
[Fact] The HTTP endpoint `/v1/sys/health` returns `200` when initialized and unsealed, `501` when not initialized, and `503` when sealed.

[Check] Inside the container, the `vault` CLI uses `VAULT_ADDR` to find the server, and by default it expects `https`. With TLS off you need `http://127.0.0.1:8200`.

**Think about it before you write it:** with this healthcheck, what will `docker compose ps` show after `up`, **before** your unseal script runs? Is that a bug or the truth?

---

## Part 11: from Vault to Spring Boot

> **Link to Part 8:** your secret is in KV. How does a Spring Boot app actually get it into `spring.datasource.password`?

[Fact] **Spring Cloud Vault** (`spring-cloud-starter-vault-config`) adds Vault as one more **property source**, which is a place Spring reads config from, next to `application.yml` and env vars.

```yaml
# application.yml (example only, WAL-0.4 is yours to design)
spring:
  application:
    name: thoupay-wallet
  config:
    import: vault://            # "also load config from Vault"
  cloud:
    vault:
      uri: http://localhost:8200
      authentication: TOKEN     # or APPROLE, KUBERNETES, … (Part 6)
      token: ${VAULT_TOKEN}     # comes from the environment, never from Git
```

What happens at startup, in order:
```
1. Spring starts reading config
2. It sees "import: vault://" → connects to Vault at the uri
3. It logs in with the chosen authentication → gets a token
4. [Fact] By default it reads KV paths named after the app, such as secret/thoupay-wallet
   (and secret/application, shared by all apps; plus profile versions like secret/thoupay-wallet/local)
5. Each key becomes a Spring property: the key spring.datasource.password → spring.datasource.password
6. The DataSource is created with that password → Flyway runs → the app starts
```

So your `application.yml` contains **no password at all**, only the address of Vault.

### What if Vault is down or sealed at startup?
[Check] With `import: vault://`, the app fails to start when Vault can't be reached. With `import: optional:vault://`, it starts anyway, without those properties.
Spring Cloud Vault also has retry settings. **Fail fast or retry is your WAL-0.4 AC 2 decision.** Think about what each choice means for a pod in Kubernetes that starts before Vault is ready.

---

## Part 12: good vs bad Vault habits, and alternatives

| Good habit | Why | Bad habit → consequence |
|---|---|---|
| One policy per app, read-only, only its own paths | A leak stays small | Every app uses the root token → one bug exposes every secret |
| Short-lived tokens | A stolen token soon stops working | Tokens that never expire → a token in an old log works forever |
| Unseal keys kept apart from the data | Stealing the disk isn't enough | Unseal key stored in the same volume → the encryption protects nothing |
| Configure Vault with scripts or code | Reproducible, like the rest of WAL-0 | Clicking in the UI → after `down -v` nobody remembers the setup |
| Healthcheck = unsealed, not "process running" | The status tells the truth | A sealed Vault shows "healthy" → the app fails and everyone looks in the wrong place |
| Enable an audit device in production | You can answer "who read this?" | [Fact] Audit is **off** until you enable it. Without it there is no record |

### Alternatives
| Tool | Good for | Downside |
|---|---|---|
| **HashiCorp Vault** | Rich features (dynamic secrets, transit), works anywhere | You run it. [Fact] Since 2023 its license is the BSL (Business Source License), not a classic open-source license |
| **OpenBao** | A community fork of Vault under an open-source license, with almost the same commands | Newer, smaller community |
| **Cloud secret managers** (AWS Secrets Manager, Azure Key Vault, GCP Secret Manager) | No server to run | Tied to one cloud |
| **Kubernetes Secrets** | Built in, simple | [Fact] Only base64-encoded by default, which is not encryption. You must turn on encryption at rest and control access |

---

## Part 13: from theory to your own implementation

> **Link to Parts 4–12:** here's where the pieces live, and how I'd approach building them. It's a process, not the solution.

### Where Vault lives in ThouPay
```
thoupay-wallet/
├── infra/compose/
│   ├── docker-compose.yaml     ← WAL-0.3: the vault service (image, volume, config mount, healthcheck)
│   ├── vault/config/…          ← WAL-0.3: the server config file (storage, listener, ui)  [your choice of folder]
│   ├── .env                    ← ignored: the unseal key + root token, local only
│   └── .env.example            ← committed: the variable names, empty
├── backend/src/main/resources/
│   └── application.yml         ← WAL-0.4: spring.config.import + Vault address, NO password
└── docs/runbooks/              ← "Vault is sealed", "after down -v: init again"
```

### How I'd approach it myself
1. **Play first:** do exercises 1 and 2 below in a throw-away container. Feel dev mode lose its data, and normal mode come back sealed.
2. **Add the service with the smallest config** that starts: storage + listener + ui. Check `docker logs`: which address does it say it listens on?
3. **Init by hand once**, put the key and token in `.env`, unseal by hand. Prove: `vault status` shows `Sealed false`.
4. **Add the healthcheck, and prove it can fail:** restart the container and watch it turn unhealthy while sealed. (Your port-9999 lesson: a check that can't fail proves nothing.)
5. **Prove AC 3:** write a test secret, `down`, `up`, unseal, read it back. Then `down -v` and see that it's gone.
6. **Then the unseal script** from your design. Prove it by restarting without touching anything.
7. **Write down what surprised you.** That goes into `design.md` as edge cases and risks.

---

## Part 14: hands-on exercises (30 min), learn by breaking it 🛠️

Before each exercise, **write down what you expect**. Afterwards, write down what happened. If they differ, that difference is the lesson.
Use throw-away containers (`docker run --rm`), not your Compose stack. Replace `<tag>` with the version you pinned.

1. **Dev mode forgets (10 min):**
   ```bash
   docker run -d --name vault-play -p 8201:8200 -e VAULT_DEV_ROOT_TOKEN_ID=play -e VAULT_DEV_LISTEN_ADDRESS=0.0.0.0:8200 hashicorp/vault:<tag>
   docker exec -e VAULT_ADDR=http://127.0.0.1:8200 -e VAULT_TOKEN=play vault-play vault kv put secret/test hello=world
   docker exec -e VAULT_ADDR=http://127.0.0.1:8200 -e VAULT_TOKEN=play vault-play vault kv get secret/test
   docker restart vault-play
   docker exec -e VAULT_ADDR=http://127.0.0.1:8200 -e VAULT_TOKEN=play vault-play vault kv get secret/test
   ```
   Expected: the last command finds nothing. Why? (Part 9.) Clean up: `docker rm -f vault-play`.
2. **Listen address (5 min):** repeat exercise 1 **without** `VAULT_DEV_LISTEN_ADDRESS`. Open http://localhost:8201. Then read `docker logs vault-play` and find the address it listens on. Explain what you see (Part 10).
3. **Exit codes (5 min):** in your real Vault (once it's in Compose), run `vault status`, then `echo $?` (Git Bash) or `$LASTEXITCODE` (PowerShell), once sealed and once unsealed. Those numbers are what your healthcheck sees.
4. **Policy says no (10 min):** in the dev Vault, write the policy from Part 7, create a token with only that policy (`vault token create -policy=…`), and try to read a different path with it. Expected: `permission denied`. Then write the policy **without** `/data/` and see it fail on the right path too (Part 8).

---

## Cheat sheet

```
Vault = a program that keeps secrets for other programs, checks who asks, and can log every access.
Data on disk is always encrypted. The key is only in memory → every restart = SEALED.
init   = once per empty volume → prints unseal key(s) + root token, ONCE. Lose the key = lose the data.
unseal = on every start. Production uses auto-unseal (cloud KMS).
Every request carries a TOKEN. Auth methods (token, AppRole, Kubernetes, OIDC…) give you one.
Default = deny. POLICIES allow paths + capabilities. KV v2 policies need secret/DATA/<path>.
Secrets engines: KV (stored values), database (dynamic users), transit (encrypt for you).
Dev mode = in memory, auto-unsealed, 127.0.0.1 only. Fine for tests, not for a stack that must keep data.
Healthy = unsealed. vault status: 0 unsealed, 2 sealed, 1 error.
Spring Cloud Vault: spring.config.import=vault:// → KV keys become Spring properties at startup.
Secret zero: the Vault credential itself is a secret. Make it short-lived and narrow.
```

## Official docs (to check details yourself)
**[Check]** Doc pages move sometimes. If a link is broken, search the page title on developer.hashicorp.com.
- Vault docs home: https://developer.hashicorp.com/vault/docs
- Seal / unseal concepts: search "Vault seal/unseal"
- Dev server mode: search "Vault dev server mode"
- Server configuration (storage, listener, `disable_mlock`): search "Vault server configuration"
- `vault status` exit codes: search "vault status command"
- `/sys/health` API: search "Vault sys/health API"
- KV v2: search "Vault KV secrets engine version 2"
- Policies: search "Vault policies"
- AppRole: search "Vault AppRole auth method"
- Docker image: https://hub.docker.com/r/hashicorp/vault
- Spring Cloud Vault reference: https://docs.spring.io/spring-cloud-vault/reference/

---

## Q&A / Knowledge check

Try to answer each one out loud **before** opening it. The questions start basic and become practical.

### Basic: do you understand the idea?

<details><summary>1. In one sentence, what is Vault, and how is it different from Keycloak?</summary>

**Answer:** Vault keeps secrets (passwords, API keys) for **programs** and controls which program may read which secret. Keycloak logs **humans** in and gives them tokens that say who they are and what roles they have.
**Why:** different users (programs vs people) and different questions ("where is the password?" vs "who is this person?").
**Common wrong answer:** "They both do security, so one can replace the other." Vault doesn't run a login page for your customers, and Keycloak isn't a password safe for your backend.
</details>

<details><summary>2. What does "sealed" mean, and why does Vault start sealed after every restart?</summary>

**Answer:** sealed = Vault has its encrypted data but not the key to read it. The key lives only in memory, so a restart loses it, and Vault needs the unseal key(s) to rebuild it.
**Why:** if the key were stored on the same disk, stealing the disk would steal the key too, and encryption would be pointless.
**Common wrong answer:** "Sealed means Vault crashed." No, the process is running fine. It just can't read its data yet.
</details>

<details><summary>3. What is the difference between <code>vault operator init</code> and <code>vault operator unseal</code>?</summary>

**Answer:** `init` runs **once** on an empty Vault: it creates the keys and prints the unseal key(s) and root token. `unseal` runs on **every start** to open an already-initialized Vault.
**Why:** init creates the safe. Unseal opens it.
**Common wrong answer:** "Run init every time it's sealed." Init on an already-initialized Vault fails, and on a new volume it creates **new** keys, so the old data could never be read with them.
</details>

<details><summary>4. What's the difference between a token and a policy?</summary>

**Answer:** a token says **who** you are (it's sent with every request). A policy says **what** that token may do on which paths.
**Why:** Vault denies everything by default, so a token without the right policy can't read anything.
</details>

### How it works inside

<details><summary>5. Your policy allows <code>secret/thoupay-wallet</code>, but the app gets <code>403 permission denied</code> on that secret. The <code>vault kv get</code> command works with the root token. Why?</summary>

**Answer:** it's KV version 2. The real path is `secret/data/thoupay-wallet`, and the policy must use that.
**Why:** the `vault kv` command adds `/data/` for you, so you never see it. Policies use the real path.
**Common wrong answer:** "Give the app the root token, then it works." It works, but now one app can read and delete every secret.
</details>

<details><summary>6. Why is dev mode wrong for your WAL-0.3 Compose stack, but fine for a Testcontainers test?</summary>

**Answer:** dev mode keeps data in memory, so `down`/`up` loses it, and that breaks WAL-0.3 AC 3. A test creates its own throw-away Vault and writes its own data, so losing it afterwards is fine, even wanted.
**Why:** whether a tool is "wrong" depends on what the environment must do.
</details>

<details><summary>7. How does a key stored in Vault end up as <code>spring.datasource.password</code> in your app?</summary>

**Answer:** Spring Cloud Vault, enabled by `spring.config.import: vault://`, logs in to Vault at startup, reads the KV path named after the app, and adds each key as a Spring property. A key named `spring.datasource.password` becomes that property.
**Why:** Vault becomes one more property source, next to `application.yml` and env vars.
</details>

### Practical: making decisions

<details><summary>8. What is "secret zero", and why can't you remove it completely?</summary>

**Answer:** the credential the app uses to log in to Vault. It is itself a secret, so it has to come from somewhere outside Vault.
**Why:** something has to prove the app's identity first. You can make it short-lived and narrow, or let the platform prove it (Kubernetes auth), but the first step of trust always exists.
**Common wrong answer:** "Put the Vault token in Vault." Then you need a token to read the token.
</details>

<details><summary>9. Your Vault healthcheck only checks "is port 8200 open?". What is wrong with that?</summary>

**Answer:** a sealed Vault still has port 8200 open, so the check says healthy while Vault can't serve any secret.
**Why:** healthy for Vault means **unsealed**. Check `vault status` (exit code 0 vs 2) or `/v1/sys/health` (200 vs 503).
**Common wrong answer:** "The container is running, so Vault is fine." That's the same lesson as Postgres and Keycloak: running ≠ ready.
</details>

<details><summary>10. Where should the unseal key live on your laptop, and where should it NOT live?</summary>

**Answer:** in the ignored `.env` (local only). Not in Git, not inside the Vault volume, not in the Compose file.
**Why:** the key must be kept apart from the encrypted data. If both sit in the same place, stealing that one place is enough.
</details>

### Real scenarios

<details><summary>11. Monday morning: the app won't start and the log says it can't read its config from Vault. Vault's container is "Up". What do you check first?</summary>

**Answer:** `vault status`: is it sealed? A laptop reboot or `docker compose up` brings Vault back sealed.
**Why:** sealed is the most common Vault problem, and "Up" only means the process is running.
**Common wrong answer:** "Run `vault operator init` again." That makes new keys on an initialized Vault (it refuses), and on a new volume it would mean starting over with empty data.
</details>

<details><summary>12. You ran <code>docker compose down -v</code> by accident. The unseal key in your <code>.env</code> no longer works. Why, and what now?</summary>

**Answer:** `-v` deleted the volume with Vault's data. The new, empty Vault isn't initialized, and your old key belonged to the old data. Run `init` again, save the new key and token, unseal, and re-create the secrets with your setup script.
**Why:** each init creates new keys for new data. That's also why setting up Vault must be scripted (WAL-0.4: "no `vault kv put` typed by hand").
</details>

<details><summary>13. A teammate says "let's give the backend the root token, it's only local". What is the senior response?</summary>

**Answer:** for a 10-minute experiment, fine. For the setup the app actually uses, no: give it a narrow, read-only policy now, because local setup becomes the template for staging and production.
**Why:** habits copy forward. A root token in local config ends up in a CI variable, then in a staging pod.
**Common wrong answer:** "Security only matters in production." Production setups are usually copied from the local one.
</details>
