---
description: Report AI workflow consumption — tokens, cost estimate and tool usage per agent
argument-hint: [period, e.g. 7d | 30d | all]
allowed-tools: Read, Bash
---

Produce the AI workflow consumption report for the period **${1:-7d}**.

Load the `ai-usage-accounting` skill, then:

```bash
./scripts/ai/usage-report.py --period ${1:-7d} --format markdown
```

Present:
1. **Totals** — tokens by kind, estimated cost, number of agent runs.
2. **By agent** — runs, tokens, estimated cost, share of spend, average per run.
3. **By model** — confirms each agent ran on its assigned model; flag any mismatch against
   CLAUDE.md §8 as a configuration problem.
4. **By ticket** — cost per delivered ticket, which is the number that actually matters.
5. **Tool histogram per agent** — *how* the tokens were spent.
6. **Observations** — at most three, each with the number behind it and a concrete action.

State clearly that cost is an **estimate** from `.claude/metrics/pricing.json` and cite its
`as_of` date. If the ledger is empty, say so and say why — never fabricate figures.
