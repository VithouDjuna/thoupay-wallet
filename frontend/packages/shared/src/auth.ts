import { UserManager, WebStorageStateStore } from "oidc-client-ts";

export type AuthEnv = {
  /** Keycloak realm URL, must equal the `iss` the API expects. */
  authority: string;
  /** Public Keycloak client of this app (PKCE, no secret). */
  clientId: string;
};

/**
 * Authorization Code + PKCE against Keycloak's own login page (D35).
 * oidc-client-ts creates the verifier/challenge itself; the password never reaches our app.
 * Tokens live in sessionStorage (closing the tab logs out), per D32 until the BFF ticket.
 */
export function createUserManager(env: AuthEnv): UserManager {
  const appUrl = `${window.location.origin}/`;
  return new UserManager({
    authority: env.authority,
    client_id: env.clientId,
    redirect_uri: appUrl,
    post_logout_redirect_uri: appUrl,
    response_type: "code",
    scope: "openid profile",
    userStore: new WebStorageStateStore({ store: window.sessionStorage }),
    automaticSilentRenew: true,
  });
}

/** After the redirect back from Keycloak: drop `?code=...&state=...` from the address bar. */
export function removeAuthParamsFromUrl(): void {
  window.history.replaceState({}, document.title, window.location.pathname);
}
