# 0001. Record architecture decisions

- **Status:** Accepted
- **Date:** 2026-12-27
- **Deciders:** human, lead-developer

## Context

This project is built largely by AI agents whose context is compacted and discarded between
sessions. A decision that exists only in a chat transcript effectively does not exist: the next
agent will re-derive it, often differently, and nobody will notice the drift until two parts of
the codebase disagree.

Human teams have the same problem more slowly. Agent teams have it within days.

## Decision

Every decision that changes the technology stack, a module boundary, the data model, a protocol,
or a security posture is recorded as a numbered ADR in `docs/adr/`, using the template in the
`adr-authoring` skill. ADRs are immutable: a reversal supersedes, it does not edit.

Every ADR must state what the decision makes **harder**, and at least one genuine alternative
with a real reason for rejection.

## Consequences

### What this makes easier
- An agent starting cold can read `docs/adr/` and know why the code looks as it does.
- Disagreements are resolved against a record rather than relitigated from memory.
- Reversing a decision is cheap and visible.

### What this makes harder
- Every significant decision costs a document. There is a real temptation to skip it for "small"
  decisions, and the boundary is a judgment call that will sometimes be got wrong.
- Stale ADRs mislead more than no ADRs. Superseding has to be disciplined.

### What we now must maintain
`docs/adr/` and the `Related` links from issues and PRs.

### What would make us revisit this
If ADRs are routinely written after the fact to satisfy the rule, they have become theatre and
the practice needs rethinking rather than enforcing.

## Alternatives considered

### Decisions captured in CLAUDE.md only
- How it would work: one living document stating current conventions.
- Why rejected: it records the *what*, not the *why*, and has no history. An agent reading only
  the current state cannot tell a deliberate choice from an accident.

### Decisions in GitHub issue comments
- How it would work: the discussion thread is the record.
- Why rejected: unsearchable at the point of need, and an agent working in a checkout does not
  have it in context.
