# Documentation

| Document | What it answers |
|---|---|
| [`ai-workflow.md`](ai-workflow.md) | Who the ten agents are, how work moves between them, where the system refuses to trust itself, and how agent cost is tracked. Five diagrams. |
| [`github-workflow.md`](github-workflow.md) | Branch model, PR lifecycle, CI gates, the two GHCR image channels, releases and rollback. Five diagrams. |
| [`org-migration.md`](org-migration.md) | Step-by-step: create the organization, transfer the repo, register the GitHub App, wire the board sync. |
| [`backlog.md`](backlog.md) | 11 epics and 52 tickets with acceptance criteria, delivery order and the reasoning behind it. Generated from `scripts/github/backlog.json`. |
| [`adr/`](adr/README.md) | Why the stack and architecture are what they are — including what each decision makes harder. |

Architecture, code conventions and the Definition of Ready/Done live in
[`../CLAUDE.md`](../CLAUDE.md), because agents load it automatically and a second copy would drift.

All diagrams are Mermaid, rendered by GitHub. Each one in this directory was verified to render
before being committed.
