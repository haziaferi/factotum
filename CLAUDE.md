# Factotum

## Start here

- `Factotum SPEC.md` says what is true. `Factotum SPEC-history.md` has one line per change. Anything visible is the owner's to decide; small wording and placement may be built first and put to the owner after (R07).
- `docs/m1-phone-app.md` says what is built, what is still to build, and how a rule is changed.
- For screens, follow `docs/screens-workflow-prompt.md`. For everything else, follow `docs/workflow-prompt.md`.
- Before each commit, run `python tools/schema_check.py`. Before a pull request, run the Gradle tasks in `.github/workflows/tests.yml`, `python tools/apicheck.py`, and `python tools/mutants.py` with the slice of each rule changed.

## How changes land

Changes reach `main` through a pull request against `main` on GitHub (haziaferi/factotum), reviewed and merged by the owner. No direct pushes to `main` from a session. Version tags: not decided.

Pick the merge method per PR:

- **Squash** by default, for feature and fix PRs.
- **Rebase-merge** when each commit was deliberately kept clean and self-contained.
- **Merge commit** only to sync branches, never for feature work.

GitHub allows all three methods on this repository, and no ruleset enforces one, so the choice is made per PR.

Merge methods recorded 2026-11-23, owner.
