#!/usr/bin/env python3
"""Render docs/backlog.md from scripts/github/backlog.json, so the two never drift.

backlog.json is the single source of truth: it also drives seed-backlog.sh.
Run this after editing it.
"""
import json
import pathlib
from collections import Counter, defaultdict

ROOT = pathlib.Path(__file__).resolve().parents[2]
data = json.loads((ROOT / "scripts/github/backlog.json").read_text())
epics = {e["id"]: e for e in data["epics"]}
tickets = data["tickets"]

by_epic = defaultdict(list)
for t in tickets:
    by_epic[t["epic"]].append(t)

prio = Counter(t["priority"] for t in tickets)
eff = Counter(t["effort"] for t in tickets)
DAYS = {"xs": 0.25, "s": 0.5, "m": 2, "l": 5}
outstanding = [t for t in tickets if t.get("status") != "done"]
days = sum(DAYS[t["effort"]] for t in outstanding)

L = [
    "# DocuForge backlog",
    "",
    "Generated from `scripts/github/backlog.json` by `scripts/github/render-backlog.py`.",
    "**Edit the JSON, not this file** — it also drives `seed-backlog.sh`, which creates the issues.",
    "",
    "## Summary",
    "",
    f"- **{len(epics)} epics**, **{len(tickets)} tickets** ({len(tickets) - len(outstanding)} already delivered in the scaffold)",
    "- Priority: " + " · ".join(f"**{prio[k]}** `{k}`" for k in
                                ["p0-critical", "p1-high", "p2-medium", "p3-low"] if prio[k]),
    "- Effort: " + " · ".join(f"**{eff[k]}** `{k}`" for k in ["xs", "s", "m", "l", "xl"] if eff[k]),
    f"- Outstanding effort: **≈{days:.0f} engineer-days** "
    f"(xs 0.25 · s 0.5 · m 2 · l 5; indicative, not a commitment)",
    "",
    "No ticket is `xl`: an `xl` is never ready and must be split (CLAUDE.md §7).",
    "",
    "## Delivery order",
    "",
    "```mermaid",
    "flowchart LR",
    '    E0["E0 Foundations<br/>& AI workflow"] --> E1["E1 Backend<br/>& job engine"]',
    '    E1 --> E2["E2 DOCX → PDF"]',
    '    E1 --> E5["E5 Security<br/>& retention"]',
    '    E1 --> E7["E7 CI/CD<br/>& GHCR"]',
    '    E2 --> E4["E4 Angular<br/>frontend"]',
    '    E2 --> E3["E3 PDF → DOCX<br/><i>the hard one</i>"]',
    '    E3 --> E8["E8 Fidelity<br/>benchmark"]',
    '    E7 --> E6["E6 Observability"]',
    '    E4 --> E10["E10 Extended<br/>formats"]',
    '    E8 --> E10',
    '    E0 -.-> E9["E9 AI tracker<br/>& guardrails"]',
    "",
    "    classDef done fill:#f0fdf4,stroke:#16a34a,color:#14532d",
    "    classDef hard fill:#fef3c7,stroke:#d97706,color:#78350f",
    "    class E0,E9 done",
    "    class E3 hard",
    "```",
    "",
    "**E2 before E3 is deliberate.** DOCX→PDF is a solved rendering problem and proves the job",
    "pipeline end to end on easy ground. PDF→DOCX is reconstruction and carries the project's real",
    "risk — it starts once the plumbing around it is known to work (ADR-0005).",
    "",
    "**E5 runs alongside E1–E3, not after.** The app ingests hostile files from the first upload",
    "endpoint; retrofitting the XXE and zip-bomb guards later means shipping them broken first.",
    "",
    "---",
    "",
]

for eid in sorted(epics, key=lambda x: int(x[1:])):
    e = epics[eid]
    ts = by_epic[eid]
    edays = sum(DAYS[t["effort"]] for t in ts if t.get("status") != "done")
    L += [f"## {eid} — {e['title']}", "",
          f"> {e['goal']}", "",
          f"{len(ts)} ticket(s) · ≈{edays:.1f} days outstanding", "",
          "| Ticket | Type | Area | Priority | Effort |", "|---|---|---|---|---|"]
    for t in ts:
        done = " ✅" if t.get("status") == "done" else ""
        L.append(f"| {t['title']}{done} | `{t['type']}` | `{t['area']}` "
                 f"| `{t['priority'].split(':')[-1]}` | `{t['effort']}` |")
    L.append("")
    for t in ts:
        done = "  ✅ *delivered in the scaffold commit*" if t.get("status") == "done" else ""
        L += [f"### {t['title']}{done}", "", t["problem"], "",
              "**Acceptance criteria**", ""]
        L += [f"- {a}" for a in t["ac"]]
        L.append("")
    L += ["---", ""]

L += [
    "## How a ticket moves",
    "",
    "`/intake` → `/refine` → `/plan` → `/implement` → `/review` → `/test` → `/release`",
    "",
    "See [`docs/ai-workflow.md`](ai-workflow.md) for the stage machine and who acts at each step,",
    "and [`docs/github-workflow.md`](github-workflow.md) for branches, CI gates and releases.",
    "",
]

out = ROOT / "docs/backlog.md"
out.write_text("\n".join(L))
print(f"wrote {out.relative_to(ROOT)} — {len(tickets)} tickets, {len(epics)} epics, ≈{days:.0f} days outstanding")
