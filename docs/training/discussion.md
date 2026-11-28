# Current discussion (2026-11-28)

## WAL-0.2 CI pipeline: ✅ Done
- PR #10 merged as `944d346` (AC 1, 2, 3 ✅). Chore PR #13 merged 2026-11-28 (README badge, runbook, screenshots, repo tidy).
- AC 3 proof: run 1 = 1m 2s, run 2 = 45s on `main`, "Entries: 6 restored (235Mb), 2 saved (98Mb)".
- Small leftover: the AC 3 test PR #12 was merged by mistake (one-line comment in `BackendApplication` on `main`). Remove it in a later code PR.

## Now: WAL-0.3 Docker Compose `core` profile
- Next step: developer updates `main` and creates `feature/WAL-0.3-compose-core`.
- Then Claude writes `prep.md`, then the design chat (one question at a time).

## How we work (agreed 2026-11-28)
- Chat: one step at a time; next step only after "done".
- Claude commits its own docs edits as separate `docs:` commits on the current branch (never code, never push).
- Docs go in the same PR as the ticket's code (`.github/CONTRIBUTING.md`).
- Training files live in `docs/training/`; `CLAUDE.md` is in `.claude/`.

## Learned in chat
- `cancel-in-progress`: groups = workflow + ref, so PR runs and `main` runs never cancel each other.
- Why `main` can go red when every PR was green: each PR was tested against the old `main`. Fix: "Require branches to be up to date".
