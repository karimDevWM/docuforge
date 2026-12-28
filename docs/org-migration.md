# Moving to an organization, and wiring the board

Run these in order. Steps 1–3 are on github.com; 4–6 are commands. Nothing here needs a code
change: every `karimDevWM/docuforge` reference was removed in advance, `gh api` calls use
`repos/{owner}/{repo}` (which `gh` resolves from the checkout) and the bootstrap scripts derive
the repository from `remote.origin.url`.

Background and trade-offs: [ADR-0007](adr/0007-organization-owned-project-board.md).

---

## 1. Create the organization

<https://github.com/organizations/plan> → Free plan. Pick a login; it becomes part of every
image path (`ghcr.io/<org>/docuforge-backend`), so choose one you will not want to change.

## 2. Transfer the repository

`docuforge` → Settings → General → *Danger Zone* → **Transfer ownership** → the new org.

GitHub redirects the old URL, so existing clones keep working. Update your remote anyway:

```bash
git remote set-url origin https://github.com/<org>/docuforge.git
```

**What does not transfer:** any container image already published under
`ghcr.io/karimdevwm/`. Nothing has been published yet, so there is nothing to lose — but publish
no images before completing this step.

## 3. Create the project board

In the organization → **Projects** → New project → **Board**.

Then add the fields the workflow expects. Field and option names must match exactly:

| Field | Type | Options |
|---|---|---|
| `Stage` | single select | `Proposed`, `Triaged`, `Ready`, `In dev`, `In review`, `Merged`, `In test`, `Verified`, `Released` |
| `Priority` | single select | `p0-critical`, `p1-high`, `p2-medium`, `p3-low` |
| `Effort` | single select | `xs`, `s`, `m`, `l`, `xl` |
| `Epic` | single select | `E0` … `E10` |

`scripts/github/bootstrap-board.sh` creates these for you if you prefer; it needs
`gh auth refresh -s project,read:org` and must run from your own machine.

Note the project **number** from its URL (`.../orgs/<org>/projects/3` → `3`).

## 4. Register the GitHub App

Organization → Settings → Developer settings → **GitHub Apps** → New GitHub App.

| Setting | Value |
|---|---|
| Name | `docuforge-project-sync` |
| Homepage | the repository URL |
| Webhook | **uncheck Active** — the App is only an API identity, it receives nothing |
| Organization permissions | **Projects: Read and write** |
| Repository permissions | **Issues: Read-only**, **Pull requests: Read-only** |
| Where can this be installed | Only on this account |

Create it, then:

1. **Generate a private key** — downloads a `.pem`. Treat it as a credential: it is not in the
   repository, and `guard-secrets.sh` blocks writing `*.pem` into the checkout.
2. Note the **App ID**.
3. **Install App** → this organization → select `docuforge` only.

> Why an App rather than a classic PAT: GitHub's user-owned project endpoints reject App and
> fine-grained tokens, leaving only a long-lived classic PAT with `project` + `repo` across your
> whole account. The organization endpoints accept an installation token — short-lived, rotated
> automatically, scoped to one org and one permission. That difference is the main reason to
> make this move.

## 5. Configure the repository

```bash
gh secret set PROJECT_APP_ID          --body "<app id>"
gh secret set PROJECT_APP_PRIVATE_KEY < /path/to/private-key.pem
gh variable set PROJECT_ORG           --body "<org>"
gh variable set PROJECT_NUMBER        --body "<project number>"
```

Delete the `.pem` afterwards. The `project sync` workflow is inert until `PROJECT_ORG` and
`PROJECT_NUMBER` are both set, so the repository stays green until this point.

## 6. Put the existing issues on the board

```bash
./scripts/github/bootstrap-board.sh        # adds all 52 issues
./scripts/github/bootstrap-protection.sh   # branch protection; needs an admin token
```

---

## Verifying it works

```bash
gh issue edit 4 --add-label stage:ready
gh run watch "$(gh run list --workflow='project sync' --limit 1 --json databaseId -q '.[0].databaseId')"
```

Issue #4 should land in **Ready** on the board. If the run fails, the script prints which field
or option it could not find — usually an option name in the project not matching the label.

---

## What this does *not* change

Agents in Claude Code cloud sessions still cannot write to the board. They are limited to
repository-scoped REST, with GraphQL and `/orgs/...` refused outright — a property of where they
run, not of what they are allowed to do. The organization improves the **credential**, not the
**transport**.

That constraint is why the design is what it is, and it is a better design than the one we would
have chosen freely: the agent sets a label, Actions holds the privileged token and does the
write. **No agent ever holds a project-scoped credential**, so compromising one yields no board
access. See [`.claude/policies/guardrails.md`](../.claude/policies/guardrails.md).

## Afterwards

- Update `.github/CODEOWNERS` from `@karimDevWM` to an org team (e.g. `@<org>/maintainers`),
  otherwise required code-owner review has no one to ask.
- Re-point `docs/` references to GHCR images if you chose an org login that differs from the
  image names you want.
