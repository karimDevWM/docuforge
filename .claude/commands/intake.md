---
description: Triage a new bug report or feature request before it becomes a ticket
argument-hint: <description of the bug or need>
allowed-tools: Read, Grep, Glob, Bash
---

Triage this incoming report. Do **not** create an issue yet — triage is a gate, not a formality.

**Report:** $ARGUMENTS

## Steps

1. **Duplicate check** — search existing issues:
   `gh api "repos/karimDevWM/docuforge/issues?state=all&per_page=100" --jq '.[] | "\(.number) \(.title)"'`
   If a duplicate exists, say so with the number and stop.
2. **Classify** — bug, feature, chore, docs, security, or spike. A bug requires that current
   behaviour contradicts a documented or reasonably expected behaviour. "I would prefer it
   differently" is a feature.
3. **Reproducibility** (bugs only) — can it be reproduced from the description alone? If not,
   list exactly what is missing and stop. Do not guess the repro steps.
4. **Severity** — per CLAUDE.md §8: `p0` is only data loss, an internet-reachable security hole,
   or the app being unusable.
5. **Area** — which `area:*` label applies, and which package it most likely touches.
6. **Security impact** — state it explicitly, even if "none".

## Output

```
Classification: <type>
Duplicate of:   <#n | none>
Reproducible:   <yes | no — missing: …>
Severity:       <p0-p3> — <why>
Area:           <area:*>
Security:       <none | description>
Verdict:        PROCEED to ticket-writer | NEEDS INFO | REJECT (<reason>)
```

Then, only on `PROCEED`, hand off: invoke the `ticket-writer` agent with this triage.
