# Token budget policy

Agents are not free. This policy makes the cost visible and bounded, and is enforced by
`.claude/hooks/budget-guard.sh`.

## The ceiling

`per_ticket_token_ceiling` in `.claude/metrics/pricing.json` — default **2,000,000 billable
tokens** per ticket (input + output + cache writes; cache *reads* are excluded, being cheap and
a sign of healthy context reuse).

| Threshold | Behaviour |
|---|---|
| 75% | a warning is injected into the agent's context: narrow the brief, prefer finishing to exploring |
| 100% | **new subagent spawns are blocked**; work in flight continues and must be reported |

Raising the ceiling requires the human's agreement, recorded on the issue. An agent may not
raise its own ceiling — that is the whole point of having one.

## Indicative budgets by effort

Guidance for `ticket-manager`, not a hard gate:

| Effort | Expected billable tokens |
|---|---|
| `xs` | < 100k |
| `s`  | < 300k |
| `m`  | < 800k |
| `l`  | < 2M |
| `xl` | must be split — never estimated |

A ticket exceeding its band by more than 2× is a signal that the **plan was wrong**, not that the
engineer was slow. Investigate the plan.

## Model discipline is the main lever

Per CLAUDE.md §8 and `agent_model_policy` in `pricing.json`. Opus costs roughly 15× Haiku per
input token. Opus is reserved for architecture, security and conversion algorithms — judgment
work where a wrong answer is expensive. Mechanical work (routing, templating, tagging) runs on
Haiku. `/workflow-report` flags any agent observed running off its assigned model.

## Anti-patterns the report should surface

- **High cache_write, low cache_read** — context rebuilt every turn; the agent is probably
  re-reading large files instead of receiving a focused brief.
- **High Bash count with high output tokens** — retry loops. Find the failing command.
- **Opus on mechanical tickets** — a misrouted handoff.
- **Cost per ticket rising while effort labels stay flat** — estimation drift; recalibrate.

## Honesty requirement

Every cost figure is an **estimate** derived from a local price table, with no billing API to
reconcile against. Reports must say so and cite the table's `as_of` date. Never present an
estimate as an amount charged.
