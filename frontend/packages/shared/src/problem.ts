/** What the UI needs from an RFC 9457 `problem+json` error (D26). */
export type Problem = {
  status: number;
  title: string;
  detail?: string;
};

export function toProblem(response: Response, body: unknown): Problem {
  if (body && typeof body === "object" && "title" in body) {
    const { title, detail } = body as { title?: unknown; detail?: unknown };
    return {
      status: response.status,
      title: String(title),
      detail: typeof detail === "string" ? detail : undefined,
    };
  }
  return { status: response.status, title: response.statusText || `HTTP ${response.status}` };
}

/** fetch() throws (no response at all) when the API is down or CORS blocks the call. */
export const API_UNREACHABLE: Problem = {
  status: 0,
  title: "Cannot reach the API",
  detail: "The API is down, or CORS blocked the call (check the browser console).",
};
