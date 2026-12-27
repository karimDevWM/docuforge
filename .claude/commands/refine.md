---
description: Refine a ticket to Definition of Ready — acceptance criteria, labels, priority, effort
argument-hint: <issue-number>
allowed-tools: Read, Grep, Glob, Bash, Edit, Write
---

Take issue **#$1** to Definition of Ready.

Read it first: `gh api repos/karimDevWM/docuforge/issues/$1 --jq '{title,body,labels:[.labels[].name],state}'`

## Sequence — both agents, in this order

1. **`ticket-writer`**: rewrite the body to the standard template with Gherkin acceptance
   criteria (load the `gherkin-acceptance-criteria` skill). Propose one label per axis with a
   one-line justification each.
2. **`ticket-manager`**: review the proposal. Score it against the prioritisation rubric and
   show the scores. Accept or challenge the effort estimate. Decide final `priority:` and
   `effort:`. Split the ticket if it is `xl` or if the criteria contain an "and".

The two must actually negotiate the labels — record the disagreement if there is one. A single
agent silently assigning all labels defeats the purpose of the split.

## Gate

Apply the `stage:ready` label only when every Definition of Ready box in CLAUDE.md §7 is ticked.
List the boxes and their state. If one is unmet, label `stage:triaged`, say which box failed,
and stop.

## Apply

```bash
gh api repos/karimDevWM/docuforge/issues/$1 -X PATCH -f body=@/tmp/claude-0/s/796132511656/scratchpad/issue-$1-body.md
gh api repos/karimDevWM/docuforge/issues/$1/labels -f "labels[]=type:…" -f "labels[]=area:…"
```
