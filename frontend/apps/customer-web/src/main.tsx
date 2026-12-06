import "@thoupay/shared/styles.css";
import { createApiClient, createUserManager, removeAuthParamsFromUrl } from "@thoupay/shared";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { AuthProvider } from "react-oidc-context";
import { App } from "./App";

const userManager = createUserManager({
  authority: import.meta.env.VITE_AUTH_AUTHORITY,
  clientId: import.meta.env.VITE_AUTH_CLIENT_ID,
});
const api = createApiClient(import.meta.env.VITE_API_BASE_URL, async () => (await userManager.getUser())?.access_token);

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <AuthProvider userManager={userManager} onSigninCallback={removeAuthParamsFromUrl}>
      <App api={api} />
    </AuthProvider>
  </StrictMode>,
);
