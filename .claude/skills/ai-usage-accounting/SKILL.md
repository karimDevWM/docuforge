---
name: ai-usage-accounting
description: Read, extend and interpret the AI workflow consumption ledger — tokens, models and tool usage per agent and per ticket. Use when asked about AI cost or token usage, when producing a workflow report, or when changing the tracking hooks.
---

# AI usage accounting

This project tracks what the agent workflow actually costs. Be precise about what is and is not
measurable, and never present an estimate as a bill.

## What is genuinely available

Every assistant turn in a transcript (JSONL) carries a `model` and a `usage` object:
`input_tokens`, `output_tokens`, `cache_creation_input_tokens`, `cache_read_input_tokens`.

**Which transcript you read is the whole correctness of this.** On `SubagentStop`,
`transcript_path` is the *main session's* transcript; the subagent's own is
`agent_transcript_path`, in a nested `subagents/` folder. Reading the former charges every
subagent for the orchestrator's turns, and it is invisible until you notice several agents
reporting byte-identical figures. `scripts/test-usage-tracker.sh` fails the build if that
regresses.

## What is not available

There is no billing API to reconcile against. Cost figures are computed from the local price
table in `.claude/metrics/pricing.json` and are **estimates**. Every report must label them as
such. Do not state a dollar figure as the amount charged.

## Moving parts

```
.claude/hooks/track-usage.sh     SubagentStop -> agent_transcript_path; Stop -> transcript_path
.claude/metrics/usage.jsonl      the ledger (append-only, one JSON object per agent run)
.claude/metrics/pricing.json     $ per million tokens, per model, with an `as_of` date
scripts/ai/usage-report.py       aggregate → Markdown + CSV
.claude/commands/workflow-report.md   /workflow-report
```

## Ledger row

```json
{
  "ts": "2026-12-27T23:04:11Z",
  "session_id": "…",
  "agent": "fullstack-devops-engineer",
  "model": "claude-sonnet-5-6",
  "ticket": "42",
  "turns": 14,
  "tokens": {"input": 18422, "output": 6133, "cache_read": 221004, "cache_write": 18110},
  "tools": {"Bash": 31, "Edit": 12, "Read": 9},
  "duration_s": 412
}
```

`ticket` is read from the current branch name (`feature/42-slug` → `42`), falling back to `null`.

## Reading a report

- **Cache read tokens dominating input** is healthy — it means context is being reused.
- **Cache write repeatedly high** means context is being rebuilt each turn; usually an agent is
  re-reading large files instead of being given a focused brief.
- **A high Bash count with high output tokens** usually means retry loops — look at what failed.
- **Opus agents dominating spend** is expected and fine; Opus volume on *mechanical* work is not.

## Rules

1. Always label cost as an estimate and cite the `as_of` date of the price table.
2. Never fabricate a usage figure. If the ledger has no row, say the data is missing and why.
3. Report by **agent and by ticket**, not just a session total — a total tells nobody what to change.
4. The ledger is append-only. Never rewrite a past row; correct with a new one.
5. The budget guardrail warns at 75% and blocks new subagent spawns past the per-ticket ceiling
   in `.claude/policies/budget.md`. It does not kill work in flight.
