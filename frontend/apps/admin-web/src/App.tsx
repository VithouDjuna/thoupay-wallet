import { type ApiClient, AppShell, type Me, MeCard, ProblemBox, useMe } from "@thoupay/shared";

/** Roles that may open the back office (requirements: staff roles). */
const BACK_OFFICE_ROLES = ["OPS_ADMIN", "FINANCE_ADMIN", "AUDITOR"];

export function App({ api }: { api: ApiClient }) {
  return (
    <AppShell appName="ThouPay Back Office">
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
      return hasBackOfficeRole(me.me) ? (
        <>
          <h1>Back office</h1>
          <MeCard me={me.me} />
        </>
      ) : (
        <>
          <ProblemBox
            problem={{
              status: 403,
              title: "No back-office access",
              detail: "Your account has no staff role. Use the customer app instead.",
            }}
          />
          <MeCard me={me.me} />
        </>
      );
  }
}

/**
 * UI hint only: hides screens the user can't use. The real check is the API
 * (`/api/v1/admin/**` needs OPS_ADMIN and returns 403 otherwise), because anyone can edit this code in DevTools.
 */
function hasBackOfficeRole(me: Me): boolean {
  return (me.roles ?? []).some((role) => BACK_OFFICE_ROLES.includes(role));
}
