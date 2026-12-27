---
description: Produce the technical plan and any ADR for a ready ticket
argument-hint: <issue-number>
allowed-tools: Read, Grep, Glob, Bash, Edit, Write
---

Produce the implementation plan for issue **#$1**.

Confirm the ticket carries `stage:ready` first. If it does not, stop and route it back to
`/refine $1`.

## Who does what

- **`lead-developer`** (primary): approach, rejected alternative with reason, files and packages
  affected, architectural risk and containment, test strategy, effort estimate.
- **`conversion-engineer`**: required if the ticket touches `area:conversion-*`. Owns the
  algorithm, the heuristics and the expected fidelity impact per class.
- **`security-auditor`**: required if the ticket touches uploads, parsing, process invocation,
  storage, or authentication. Produces the threat delta, not a full audit.

## Deliverables

1. A plan comment on the issue, in the structure above.
2. An **ADR** in `docs/adr/` if this changes the stack, a module boundary, the data model, a
   protocol, or a security posture (load the `adr-authoring` skill).
3. The effort estimate handed to `ticket-manager` for acceptance.

## Then

Label `stage:in-dev` and hand off to `fullstack-devops-engineer` via `/implement $1`.
