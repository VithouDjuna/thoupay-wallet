import type { ReactNode } from "react";
import { useAuth } from "react-oidc-context";

/** Page frame: app name, logged-in user, logout. Shows the login screen until the user is authenticated. */
export function AppShell({ appName, children }: { appName: string; children: ReactNode }) {
  const auth = useAuth();

  let content: ReactNode;
  if (auth.isLoading || auth.activeNavigator) {
    content = <p className="muted">Loading…</p>;
  } else if (auth.error) {
    content = (
      <div className="card problem" role="alert">
        <strong>Login failed</strong>
        <p>{auth.error.message}</p>
        <button onClick={() => void auth.signinRedirect()}>Try again</button>
      </div>
    );
  } else if (!auth.isAuthenticated) {
    content = (
      <div className="card center">
        <p>You are not logged in.</p>
        <button onClick={() => void auth.signinRedirect()}>Log in with Keycloak</button>
      </div>
    );
  } else {
    content = children;
  }

  return (
    <div className="page">
      <header className="topbar">
        <span className="brand">{appName}</span>
        {auth.isAuthenticated && (
          <span className="user">
            {auth.user?.profile.preferred_username}
            <button className="link" onClick={() => void auth.signoutRedirect()}>
              Log out
            </button>
          </span>
        )}
      </header>
      <main>{content}</main>
    </div>
  );
}
