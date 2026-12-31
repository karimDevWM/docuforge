# Guardrails

A guardrail is **enforced**, not requested. Everything here is backed by a hook or a
`permissions.deny` rule in `.claude/settings.json`. If a rule is not enforced by code, it belongs
in `policies/workflow.md` as a policy, not here.

> The distinction matters: an agent can reason its way past a document. It cannot reason its way
> past a non-zero exit code.

## Hard blocks — `guard-git.sh` (PreToolUse: Bash)

| Blocked | Reason |
|---|---|
| `git push --force` / `-f` | shared history is never rewritten |
| any `git push` targeting `main` | agents never push to `main`; promotion is a release PR (CLAUDE.md §6) |
| `git reset --hard` | discards work irreversibly; use `revert` or `stash` |
| `git clean -f*` | deletes untracked work |
| deleting `develop` or `main` | protected branches |
| `--no-verify` on commit or push | local gates are not optional |
| deleting a published tag | a bad release is superseded, never erased |
| `rm -rf` outside build output / scratchpad | blast radius |

## Hard blocks — `guard-stage.sh` (PreToolUse: Bash)

Refuses a `stage:*` label that skips forward past the next stage. Moving backwards is allowed —
rework is normal. Reading the current stage from GitHub rather than from the agent's belief is
the point: the agent that skipped a stage is the one that thinks it did not.

## Hard blocks — `guard-merge.sh` (PreToolUse: Bash)

A merge is refused unless GitHub itself confirms, independently of anything the agent says:

| Checked | Why |
|---|---|
| base is `develop` | `main` is promoted by a release PR the human approves |
| latest review is APPROVED | not merely "a review exists" — a later CHANGES_REQUESTED wins |
| zero unresolved review threads | an unresolved thread is an unanswered objection |
| zero failing checks | a check still running is not a pass |
| linked issue has `Verdict: VERIFIED` | this is what #53 merged without |
| fewer than 2 REJECTED verdicts | the test-fix loop breaker |

## Hard blocks — `guard-secrets.sh` (PreToolUse: Write, Edit, Bash)

- Writing `.env`, `.env.*`, `*.pem`, `*.p12`, `*.jks`, `*id_rsa*`, `*.keystore`.
- `git add` of any `.env` file.
- Content containing a credential-shaped literal: GitHub tokens (`ghp_`, `github_pat_`),
  Anthropic keys (`sk-ant-`), AWS keys (`AKIA…`), PEM private key headers, JWTs.
- A hardcoded assignment to `password`/`secret`/`api_key`/`token`/`private_key`.
- `.env.example`, `docs/**` and `*.md` are exempt so placeholders can be documented.

## Hard blocks — `guard-pipeline-owner.sh` (PreToolUse: Write, Edit)

Only `fullstack-devops-engineer` (and the human) may edit `.github/workflows/**`.

This is the structural fix for the conflict of interest in the original design: `lead-developer`
**specifies** the gates and **reviews** the YAML, `security-auditor` **audits** its output, and
neither can quietly rewrite the gate they are grading.

## Automatic — `format-java.sh` (PostToolUse: Write, Edit)

Runs `spotless:apply` on edited Java and `prettier` on edited frontend files. Non-blocking by
design: a formatter outage must not stop delivery, and formatting must never reach review as
a finding.

## Budget — `budget-guard.sh` (PreToolUse: Agent, Task)

Warns at 75% of the per-ticket token ceiling; blocks **new subagent spawns** at 100%. It never
interrupts work already running. See `budget.md`.

## Credential boundary: agents never hold a project token

Agents in Claude Code cloud sessions are confined to repository-scoped REST
(`repos/{owner}/{repo}/...`); GraphQL and `/orgs/...` are refused outright. That is a property
of where they run, not a setting — no token lifts it.

So board writes work like this instead:

```
agent sets stage:* label  →  (repo-scoped REST, already allowed)
    │
    └─> `project sync` workflow  →  GitHub App installation token  →  Projects v2 REST
```

The privileged credential lives in Actions. The agent triggers the write by labelling and can
never perform it, so compromising an agent yields no board access. Keep it that way: do not add
a project-scoped token to this repository's agent configuration, and do not move the board write
into an agent. See [ADR-0007](../../docs/adr/0007-organization-owned-project-board.md).

## GitHub-side guardrails (configured on the repository, not here)

These must be set once via `scripts/github/bootstrap-protection.sh`:

- `main` and `develop`: require a PR, require status checks, require one approving review,
  dismiss stale approvals, require conversation resolution, block force-push and deletion.
- `main` additionally: restrict who may merge to the repository owner.
- Actions: `GITHUB_TOKEN` default permissions read-only; elevate per workflow.

## What is deliberately *not* blocked

- Reading any source file. Agents need context; starving them produces worse, not safer, work.
- `git push` of a feature branch — it is asked for, not denied, so the human sees it.
- Network access beyond the configured allowlist is handled by the environment, not by a hook.
