import { type ApiClient, AppShell, MeCard, ProblemBox, useMe } from "@thoupay/shared";

export function App({ api }: { api: ApiClient }) {
  return (
    <AppShell appName="ThouPay Wallet">
      <Profile api={api} />
    </AppShell>
  );
}

function Profile({ api }: { api: ApiClient }) {
  const me = useMe(api);

  switch (me.status) {
    case "loading":
      return <p className="muted">Loading your profile…</p>;
    case "error":
      return <ProblemBox problem={me.problem} />;
    case "ok":
      return (
        <>
          <h1>Hello, {me.me.username}</h1>
          <MeCard me={me.me} />
        </>
      );
  }
}
