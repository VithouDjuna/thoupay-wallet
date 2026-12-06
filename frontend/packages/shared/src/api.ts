import createClient, { type Client, type Middleware } from "openapi-fetch";
import type { components, paths } from "./api/schema";

export type ApiClient = Client<paths>;
export type Me = components["schemas"]["MeRecord"];

/**
 * Typed client generated from the API's OpenAPI spec (`npm run gen:api`).
 * Every request gets the current access token as `Authorization: Bearer ...`.
 */
export function createApiClient(baseUrl: string, getAccessToken: () => Promise<string | undefined>): ApiClient {
  const client = createClient<paths>({ baseUrl });
  const bearerToken: Middleware = {
    async onRequest({ request }) {
      const token = await getAccessToken();
      if (token) {
        request.headers.set("Authorization", `Bearer ${token}`);
      }
      return request;
    },
  };
  client.use(bearerToken);
  return client;
}
