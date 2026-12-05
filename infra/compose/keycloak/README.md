# Keycloak realm for local development

**LOCAL DEV ONLY. Production never imports this file.**

- `import/thoupay-realm.json`: the `thoupay` login setup (clients, roles, test users).
  Keycloak loads it on a fresh start.
- **No secrets inside.** Signing keys and client secrets are removed;
  Keycloak makes new random ones on import.
- **Test users are kept on purpose:** throwaway passwords, listed in the runbook. Never real passwords.
- To update it: change things in the admin UI, then run `bash export-realm.sh`.
  It removes the secrets and fails if any are left.
