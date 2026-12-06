import { useEffect, useState } from "react";
import type { ApiClient, Me } from "./api";
import { API_UNREACHABLE, type Problem, toProblem } from "./problem";

export type MeState =
  | { status: "loading" }
  | { status: "ok"; me: Me }
  | { status: "error"; problem: Problem };

/** Loads `GET /api/v1/me` once. `api` must be a stable instance (created outside React). */
export function useMe(api: ApiClient): MeState {
  const [state, setState] = useState<MeState>({ status: "loading" });

  useEffect(() => {
    let cancelled = false;
    api
      .GET("/api/v1/me")
      .then(({ data, error, response }) => {
        if (cancelled) return;
        setState(data ? { status: "ok", me: data } : { status: "error", problem: toProblem(response, error) });
      })
      .catch(() => {
        if (!cancelled) setState({ status: "error", problem: API_UNREACHABLE });
      });
    return () => {
      cancelled = true;
    };
  }, [api]);

  return state;
}

export function MeCard({ me }: { me: Me }) {
  return (
    <dl className="card me">
      <dt>Username</dt>
      <dd>{me.username}</dd>
      <dt>Subject (sub)</dt>
      <dd>
        <code>{me.sub}</code>
      </dd>
      <dt>Roles</dt>
      <dd>{me.roles && me.roles.length > 0 ? me.roles.join(", ") : <em>none</em>}</dd>
    </dl>
  );
}

export function ProblemBox({ problem }: { problem: Problem }) {
  return (
    <div className="card problem" role="alert">
      <strong>
        {problem.status > 0 ? `${problem.status} ` : ""}
        {problem.title}
      </strong>
      {problem.detail && <p>{problem.detail}</p>}
    </div>
  );
}
