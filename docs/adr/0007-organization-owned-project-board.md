# 0007. Move the repository and board under an organization

- **Status:** Accepted
- **Date:** 2026-12-28
- **Deciders:** human, lead-developer
- **Related:** [0001](0001-record-architecture-decisions.md)

## Context

The delivery workflow is driven by `stage:*` labels, and the Kanban board is meant to reflect
those stages. For that to happen automatically, something must write to a Projects v2 board.

Three facts constrain the design, all verified against GitHub's documentation:

1. **`GITHUB_TOKEN` cannot do it.** GitHub states plainly: *"GITHUB_TOKEN is scoped to the
   repository level and cannot access projects. To access projects you can either create a
   GitHub App (recommended for organization projects) or a personal access token (recommended
   for user projects)."*

2. **Agents cannot do it either.** Claude Code cloud sessions are restricted to
   repository-scoped REST (`repos/{owner}/{repo}/...`). GraphQL is refused outright, and so is
   any `/orgs/...` or `/users/...` route. No token changes this — it is a property of where the
   agent runs, not of what it is permitted to do.

3. **The write routes exist for both owner types, but the usable credentials differ.** The
   Projects v2 REST API offers `POST/PATCH/DELETE .../projectsV2/{n}/items` under both
   `/orgs/{org}` and `/users/{username}`. However, GitHub documents every **user-owned**
   endpoint as: *"This endpoint does not work with GitHub App user access tokens, GitHub App
   installation access tokens, or fine-grained personal access tokens."* The organization
   endpoints work with all three, needing only *"Projects" organization permissions (write)*.

So with a user-owned board the only usable credential is a **classic PAT** carrying `project`
and `repo` scopes — a long-lived, broadly-scoped secret sitting in repository secrets, able to
reach every repository the owner can.

## Decision

Create a GitHub organization, transfer `docuforge` into it, and create the project board at the
organization level.

Board writes are performed by a **GitHub App installation token** minted per workflow run, with
only *Projects: read & write* on the organization plus read access to issues and pull requests.

Agents never hold a project credential. They set a `stage:*` label through the repository-scoped
REST they already have; the `project sync` workflow reacts and writes the board.

## Consequences

### What this makes easier
- **The long-lived classic PAT disappears.** Installation tokens are short-lived, automatically
  rotated, and scoped to one organization and a narrow permission set.
- Board writes use REST rather than GraphQL, so the sync script is ordinary `gh api` calls that
  can be read and tested rather than opaque mutation documents.
- Teams, org-level branch rulesets and org-wide secrets become available.
- The credential boundary is now structural: compromising an agent does not yield board access,
  because the agent never has it.

### What this makes harder
- **Transferring the repository rewrites its identity.** Every `karimDevWM/docuforge` reference
  would break; they have been removed in advance (see below), but the GHCR image paths change,
  which means any already-published image tag is orphaned under the old owner.
- A GitHub App is one more thing to register, install, and whose private key must be rotated.
- `CODEOWNERS` should move from an individual to an organization team to be worth anything.
- Organizations have their own billing, member and policy settings — real administration that a
  personal account does not require.
- **This does not unblock agents in cloud sessions.** They still cannot write the board directly.
  The organization improves the *credential*, not the *transport*.

### What we now must maintain
The App registration and its private key, the `PROJECT_ORG` and `PROJECT_NUMBER` repository
variables, and the `Stage` field options staying in step with the `stage:*` labels.

### What would make us revisit this
If the project never grows past one person, the organization is administrative overhead for a
security property nobody is attacking. The honest trigger to reverse would be: no second
contributor within six months and no external exposure.

## Preparation already done

All 37 hardcoded `karimDevWM/docuforge` references were removed before any transfer:
`gh api` calls use `repos/{owner}/{repo}`, which `gh` resolves from the checkout; the bootstrap
scripts derive `REPO` from `remote.origin.url`; image paths and the cosign identity are
parameterised. The transfer should therefore require no code change.

## Alternatives considered

### Keep the user-owned board, use a classic PAT
- How it would work: a `project`+`repo` classic PAT in repository secrets; the same sync workflow.
- Why rejected: it is the one option that *works today with no setup*, and it was tempting for
  that reason. But a long-lived token with `repo` scope across the owner's entire account, stored
  where every workflow run can read it, is a poor trade for saving an afternoon — particularly in
  a repository that deliberately gives agents no standing credentials.

### Keep the user-owned board and sync it manually
- How it would work: the human drags cards; built-in automations handle add, close and merge.
- Why rejected: GitHub's built-in workflows can set Status on item-added, issue-closed and
  PR-merged, but **none of them can set Status from a label**. The stage machine has nine states
  and only three would ever move on their own.

### Run the sync from a self-hosted runner or the human's machine
- How it would work: a local cron or a `gh` alias.
- Why rejected: the board would be correct only while someone's laptop is open, which is worse
  than no automation because it looks automated.
