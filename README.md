# DocuForge

Convert Word documents to PDF, and PDF documents back to **editable** Word.

> **Status: scaffold.** The repository, conventions, agent workflow and backlog exist.
> The application does not yet — it is built from epic E1 onward.
> See [`docs/backlog.md`](docs/backlog.md) for what is planned and in what order.

---

## The two directions are not symmetric

| Direction | What it is | Difficulty |
|---|---|---|
| **DOCX → PDF** | rendering a known document model onto pages | solved; LibreOffice does it well |
| **PDF → DOCX** | **reconstructing** paragraphs, headings and tables from positioned glyphs | the hard problem, and the point of this project |

A PDF contains no paragraphs, no headings, no tables and no reading order — only glyphs at
coordinates. Everything semantic has to be inferred.

**"Editable" is a contract here, not a word.** Output made of absolutely-positioned text boxes
is a defect, not a partial success ([ADR-0005](docs/adr/0005-conversion-engine-strategy.md)).
Conversion quality is measured against a benchmark corpus with published per-class scores — never
eyeballed.

---

## Stack

Java 21 · Spring Boot 3.5 · PostgreSQL 16 · Angular 19 · LibreOffice · PDFBox · POI · Tesseract
· Docker → GHCR. The reasoning, including what each choice makes *harder*, is in
[`docs/adr/`](docs/adr/README.md).

---

## Built by an agent team

Delivery runs through ten specialised agents defined in [`.claude/`](.claude), each pinned to a
model by the cost of being wrong: Haiku for routing and templating, Sonnet for implementation,
Opus for architecture, security and the conversion algorithms.

```
/intake → /refine → /plan → /implement → /review → /test → /release
```

The design deliberately prevents the system from trusting itself:

- **`security-auditor` is independent of `lead-developer`** — an agent will not fail a gate it designed.
- **`lead-developer` specifies CI gates; `fullstack-devops-engineer` implements them.** A hook
  blocks anyone else from editing `.github/workflows/**`, so a reviewer cannot quietly rewrite
  the gate under review.
- **`client-simulator` writes proposals, never issues.** It has no authority to create work.
- **Loop breakers**: 3 review rounds, 2 test-fix cycles, then it stops and asks a human.
- **Evidence standard**: a test result must quote output from a run that actually happened.

Policy is a document; a **guardrail is an exit code**. Force-pushes, pushes to `main`,
`--no-verify`, secret-shaped literals and `.env` files are blocked by hooks, and every rule is
covered by a test:

```bash
./scripts/test-hooks.sh     # 28 checks: each guardrail blocks its case and allows normal work
```

Full description and diagrams: [`docs/ai-workflow.md`](docs/ai-workflow.md).

---

## Agent cost is tracked

Hooks append one row per agent run to a ledger — model, tokens, tools, and the ticket inferred
from the branch name:

```bash
./scripts/ai/usage-report.py --period 30d    # or /workflow-report
```

Reports break spend down by agent, model and **ticket**, flag agents running off their assigned
model, and show a tool histogram so you can see *how* the tokens went. A budget guardrail warns
at 75% of a per-ticket ceiling and blocks new agent spawns at 100%.

Token counts are measured facts from the session transcript. **Every cost figure is an estimate**
from a local price table — there is no billing API to reconcile against, and the reports say so.

---

## Documentation

| | |
|---|---|
| [`CLAUDE.md`](CLAUDE.md) | architecture, conventions, security rules, Definition of Ready/Done |
| [`docs/ai-workflow.md`](docs/ai-workflow.md) | the ten agents, the stage machine, guardrails, the tracker |
| [`docs/github-workflow.md`](docs/github-workflow.md) | branches, PR lifecycle, CI gates, GHCR channels, releases |
| [`docs/backlog.md`](docs/backlog.md) | 11 epics, 52 tickets, delivery order and reasoning |
| [`docs/adr/`](docs/adr/README.md) | why the stack and the architecture are what they are |

---

## Setting up the repository

```bash
./scripts/github/bootstrap-labels.sh      # labels + epic milestones
./scripts/github/seed-backlog.sh          # the backlog as GitHub issues
```

```bash
./scripts/github/bootstrap-protection.sh  # branch protection  — run locally, needs admin scope
./scripts/github/bootstrap-board.sh       # the Kanban project — run locally
```

The last two use GitHub APIs a Claude Code cloud session cannot reach: cloud sessions are
confined to repository-scoped REST, with GraphQL and `/orgs/...` refused outright. They are
committed as scripts so the step is reproducible rather than remembered.

Once the board exists, agents move cards by setting a `stage:*` label and the `project sync`
workflow does the write with a GitHub App token — **no agent ever holds a project credential**.
Setup: [`docs/org-migration.md`](docs/org-migration.md) · reasoning:
[ADR-0007](docs/adr/0007-organization-owned-project-board.md).

---

## Licence

Not yet chosen. Private repository.
