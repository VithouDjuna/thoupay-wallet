import react from "@vitejs/plugin-react";
import { defineConfig } from "vite";

export default defineConfig({
  plugins: [react()],
  // Keycloak only accepts the redirect URI http://localhost:5173/* for this client,
  // and the API's CORS allows only this origin: never fall back to another port.
  server: { port: 5173, strictPort: true },
  preview: { port: 5173, strictPort: true },
});
