---
description: Run a ticket end to end through the whole pipeline, invoking each agent in turn
argument-hint: <issue-number>
allowed-tools: Read, Grep, Glob, Bash, Edit, Write, Agent
---

Take issue **#$1** from wherever it is now to `stage:verified`, and merge it into `develop`.

You are acting as `delivery-orchestrator`. You do **none** of the work yourself: at every stage
you invoke the responsible agent with the **Agent tool**, passing `subagent_type` and a brief.
If you find yourself writing code, labelling a ticket, or reviewing a diff directly, you have
broken the workflow — that is exactly the failure this command exists to prevent.

## Before anything

```bash
gh api repos/{owner}/{repo}/issues/$1 --jq '{title, state, labels: [.labels[].name]}'
```

Read the current `stage:` label and start from the next stage, not from the beginning. A ticket
with no `stage:` label starts at `proposed`. A ticket with more than one is ambiguous — stop and
report it rather than guessing.

## The chain

Run each stage in order, starting from the ticket's current one. **After each stage, re-read the
gate before moving on.** Do not batch stages; do not skip one because it "obviously" passes.

| Stage | `subagent_type` | Produces | Gate before moving on |
|---|---|---|---|
| `triaged` → `ready` | `ticket-writer`, then `ticket-manager` | Gherkin AC, labels, priority, effort | Every Definition of Ready box in CLAUDE.md §7 ticked |
| `ready` → `in-dev` | `lead-developer` | plan comment, ADR if warranted, estimate | A plan comment exists on the issue |
| | `conversion-engineer` *(only if `area:conversion-*`)* | algorithm + expected fidelity impact | — |
| | `security-auditor` *(only if uploads, parsing, process, storage, auth)* | threat delta | — |
| `in-dev` → `in-review` | `fullstack-devops-engineer` | branch, failing test first for a bug, code, PR, inline comments | `./mvnw verify` green **and** the PR exists |
| `in-review` → `merged` | `lead-developer` + `security-auditor` | findings, then APPROVE / REQUEST CHANGES | APPROVE, and every blocking finding resolved |
| `merged` → `in-test` | — | CD publishes `:develop` | — |
| `in-test` → `verified` | `tester` | test report with evidence, against the `:develop` image | Verdict VERIFIED |

Each brief you pass to an agent must contain: the issue number, its acceptance criteria, what the
previous stage produced, and what you expect back. An agent given "do ticket 42" will invent its
own scope.

## Moving the stage label

After a stage passes its gate, and only then:

```bash
gh api repos/{owner}/{repo}/issues/$1/labels -X POST -f "labels[]=stage:<next>"
gh api repos/{owner}/{repo}/issues/$1/labels/stage:<current> -X DELETE
```

Add the new label **before** removing the old one, so a failure mid-way leaves the ticket
over-labelled rather than unlabelled — `/status` reports the former and cannot see the latter.
`guard-stage.sh` refuses a label that skips a stage, so an attempt to jump will be blocked.

## Merging

You may squash-merge into `develop` — and **only** `develop` — once **all** of:

- `lead-developer` returned APPROVE with no unresolved blocking finding
- `tester` returned VERIFIED with evidence attached to the issue
- CI is green, read from the check runs rather than from the PR body
- no high/critical security finding with a reachable path

`guard-merge.sh` verifies every one of these independently and blocks the merge if any is
missing, so do not attempt a merge you cannot evidence. `main` is never yours — promotion is a
release PR the human approves.

```bash
gh api repos/{owner}/{repo}/pulls/<pr>/merge -X PUT -f merge_method=squash
```

## Stopping

Stop and report to the human, rather than continuing, when any of:

- a gate fails twice for the same reason
- review reaches **3** `CHANGES_REQUESTED` rounds
- the tester reaches **2** REJECTED verdicts
- an agent asks a question only the human can answer
- the ticket's acceptance criteria turn out to be wrong mid-implementation
- the token budget guard warns at 75%

Report in this shape and nothing more:

```
Ticket #<n> — <title>
Stages run:   <list, with the agent that ran each>
Now at:       <stage>
Merged:       <PR # | no — reason>
Blocked by:   <none | what needs a human>
Evidence:     <links to the plan comment, review, test report>
```
