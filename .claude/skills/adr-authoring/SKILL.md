---
name: adr-authoring
description: Write or amend an Architecture Decision Record. Use when a stack choice, module boundary, data model, protocol, or security posture is being decided or revisited, or when asked for an ADR.
---

# Architecture Decision Records

An ADR records *why*, so the reason survives context compaction and staff turnover. A decision
that exists only in a chat transcript does not exist.

## When one is required

- the technology stack or a major dependency changes
- a module boundary or dependency direction changes
- the data model or a protocol changes
- a security posture or a default changes
- a previously recorded decision is reversed (supersede it, never edit it away)

## Location and naming

`docs/adr/NNNN-kebab-case-title.md`, zero-padded sequential. Never renumber.

## Template

```markdown
# NNNN. <Decision in the imperative: "Use PostgreSQL for job state">

- **Status:** Proposed | Accepted | Superseded by [NNNN](NNNN-x.md) | Deprecated
- **Date:** YYYY-MM-DD
- **Deciders:** <agents/humans>
- **Related:** #<issues>, [NNNN](...)

## Context
<The forces. What problem, what constraints, what we know and do not know.
State facts, not the conclusion.>

## Decision
<What we will do, in the active voice. One paragraph.>

## Consequences

### What this makes easier
### What this makes harder
### What we now must maintain
### What would make us revisit this

## Alternatives considered

### <Alternative A>
- How it would work:
- Why rejected:

### <Alternative B>
...
```

## Rules

1. **"What this makes harder" is mandatory and must be non-empty.** A decision with no stated
   downside has not been analysed; it has been rationalised.
2. At least one genuine alternative, with a real reason for rejection. "Not suitable" is not
   a reason.
3. Status `Accepted` only after the deciders named actually agreed.
4. To reverse a decision: set the old ADR to `Superseded by`, write a new one. Never rewrite
   history — the wrong turn is part of the record.
5. Link the ADR from the issue and from the PR that implements it.
