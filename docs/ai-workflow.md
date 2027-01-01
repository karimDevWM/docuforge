# The DocuForge AI workflow

Ten agents, ten commands, nine hooks, three policies. This document explains what each is for,
how work moves between them, and where the system is deliberately prevented from trusting itself.

Everything lives under `.claude/`. The entry points are the slash commands; everything else is
machinery.

---

## 1. Why it is shaped this way

The design started from seven actors. Five changes were made, each for a specific failure it
prevents:

| Change | Failure it prevents |
|---|---|
| Added `delivery-orchestrator` | the human becoming the message bus for every handoff |
| Split `security-auditor` out of `lead-developer` | an agent grading a gate it designed |
| Added `conversion-engineer` | the hardest part of the product being done by a generalist |
| `client-simulator` writes proposals, never issues | an agent inventing unbounded work |
| `lead-developer` **specifies** CI gates, the engineer **implements** them | a reviewer silently rewriting the gate under review |

The last one is enforced by a hook, not by trust — see §5.

---

## 2. The actors

```mermaid
flowchart TB
    H(["👤 Human<br/>client · bug reporter · final authority"])

    subgraph INTAKE["Intake"]
        CS["client-simulator<br/><i>haiku</i><br/>proposals only"]
        TW["ticket-writer<br/><i>haiku</i><br/>issue text · Gherkin AC"]
        TM["ticket-manager<br/><i>sonnet</i><br/>priority · effort · scope"]
    end

    subgraph DESIGN["Design"]
        LD["lead-developer<br/><i>opus</i><br/>architecture · ADR · review"]
        CE["conversion-engineer<br/><i>opus</i><br/>algorithms · fidelity"]
        SA["security-auditor<br/><i>opus</i><br/>independent · read-only"]
    end

    subgraph BUILD["Build & verify"]
        FS["fullstack-devops-engineer<br/><i>sonnet</i><br/>code · pipelines · PRs"]
        TE["tester<br/><i>sonnet</i><br/>executes · evidences"]
        RM["release-manager<br/><i>haiku</i><br/>SemVer · tags · rollback"]
    end

    DO{{"delivery-orchestrator<br/><i>haiku</i> · routing only"}}

    H -->|"bug / request"| TW
    H -.->|"approves"| CS
    CS -->|"PROP-*.md"| H
    TW <-->|"negotiate labels"| TM
    TM <-->|"priority vs risk"| LD
    LD <-->|"stack & approach"| FS
    LD --> CE
    LD --> SA
    FS -->|"PR"| LD
    SA -.->|"findings, no writes"| LD
    FS -->|"test cases"| TE
    TE -->|"evidence"| FS
    TM -->|"go / no-go"| RM
    RM -->|"release PR"| H

    DO -.->|routes| INTAKE
    DO -.->|routes| DESIGN
    DO -.->|routes| BUILD

    classDef human fill:#1f2937,stroke:#111827,color:#f9fafb
    classDef haiku fill:#ecfdf5,stroke:#059669,color:#064e3b
    classDef sonnet fill:#eff6ff,stroke:#2563eb,color:#1e3a5f
    classDef opus fill:#fef3c7,stroke:#d97706,color:#78350f
    classDef orch fill:#f5f3ff,stroke:#7c3aed,color:#4c1d95
    class H human
    class CS,TW,RM haiku
    class TM,FS,TE sonnet
    class LD,CE,SA opus
    class DO orch
```

Colour is the model: 🟩 Haiku · 🟦 Sonnet · 🟨 Opus. Model choice is the main cost lever — Opus
is reserved for judgment work where a wrong answer is expensive.

---

## 3. The delivery pipeline

```mermaid
stateDiagram-v2
    direction LR
    [*] --> PROPOSED: human report<br/>or approved proposal
    PROPOSED --> TRIAGED: /intake<br/>dedupe · classify · severity
    PROPOSED --> [*]: duplicate / rejected
    TRIAGED --> READY: /refine<br/>Gherkin AC · labels · priority
    TRIAGED --> TRIAGED: Definition of Ready unmet
    READY --> IN_DEV: /plan<br/>approach · ADR · estimate
    IN_DEV --> IN_REVIEW: /implement<br/>branch · tests · PR
    IN_REVIEW --> IN_DEV: REQUEST CHANGES<br/>(max 3 rounds)
    IN_REVIEW --> MERGED: /review APPROVE<br/>+ human merges
    MERGED --> IN_TEST: develop image published
    IN_TEST --> VERIFIED: /test · evidence attached
    IN_TEST --> IN_DEV: REJECTED<br/>(max 2 cycles)
    VERIFIED --> RELEASED: /release · human approves tag
    RELEASED --> [*]

    note right of IN_REVIEW
        Round 4 → escalate to human.
        Agents do not ping-pong.
    end note
    note right of IN_TEST
        Cycle 3 → escalate.
        The ticket is probably mis-specified.
    end note
```

---

## 4. One ticket, end to end

```mermaid
sequenceDiagram
    autonumber
    actor H as 👤 Human
    participant TW as ticket-writer
    participant TM as ticket-manager
    participant LD as lead-developer
    participant SA as security-auditor
    participant FS as fullstack-engineer
    participant TE as tester
    participant GH as GitHub

    H->>TW: /intake "scanned PDFs come back empty"
    Note over TW: dedupe · classify · severity
    TW->>GH: create issue + Gherkin AC
    TW->>TM: propose labels (type/area/priority/effort)
    TM-->>TW: challenge effort s → m
    TM->>GH: stage:ready

    H->>LD: /plan 42
    LD->>LD: approach + rejected alternative
    LD->>GH: ADR-0007 + plan comment
    LD->>TM: estimate m (2 days)

    H->>FS: /implement 42
    FS->>FS: failing regression test first
    FS->>GH: branch · commits · PR → develop
    FS->>GH: inline comments on own hunks

    H->>LD: /review 42
    LD->>SA: diff touches PDF parsing
    SA-->>LD: [HIGH] CWE-611 XXE at PdfMetadataReader:44
    LD-->>FS: REQUEST CHANGES (round 1/3)
    FS->>GH: secure factory + XXE payload test
    LD-->>FS: APPROVE
    H->>GH: merge → develop
    GH->>GH: CD publishes :develop

    H->>TE: /test 42
    TE->>TE: pull :develop · compose up · Playwright
    TE->>GH: report w/ evidence → VERIFIED
```

Note what the human actually does: triggers each stage, merges, approves releases. Not the
content — the authority.

---

## 5. Where the system does not trust itself

Policy is a document; a guardrail is an exit code. These are hooks.

```mermaid
flowchart LR
    A["Agent<br/>tool call"] --> PRE{PreToolUse}

    PRE -->|Bash| G1["guard-git.sh"]
    PRE -->|Bash · Write · Edit| G2["guard-secrets.sh"]
    PRE -->|Write · Edit| G3["guard-pipeline-owner.sh"]
    PRE -->|Agent · Task| G4["budget-guard.sh"]

    G1 -->|"force-push · push main<br/>reset --hard · --no-verify"| X1(["BLOCK exit 2"])
    G2 -->|".env · PAT · AWS key<br/>PEM · hardcoded secret"| X1
    G3 -->|"non-engineer edits<br/>.github/workflows/**"| X1
    G4 -->|"≥100% token ceiling"| X1
    G4 -->|"≥75%"| W(["warn in context"])

    G1 & G2 & G3 & G4 -->|pass| EXEC["tool executes"]
    EXEC --> POST{PostToolUse}
    POST -->|"*.java → spotless<br/>*.ts → prettier"| FMT["format-java.sh<br/><i>non-blocking</i>"]
    EXEC --> STOP{"Stop ·<br/>SubagentStop"}
    STOP --> TRK["track-usage.sh<br/>→ usage.jsonl"]

    classDef block fill:#fef2f2,stroke:#dc2626,color:#7f1d1d
    classDef warn fill:#fffbeb,stroke:#d97706,color:#78350f
    classDef ok fill:#f0fdf4,stroke:#16a34a,color:#14532d
    class X1 block
    class W warn
    class EXEC,FMT,TRK ok
```

All of these are tested — see "Verifying the guardrails" below.

Three more guardrails live on GitHub rather than in a hook, because a hook only binds agents
working in this checkout: branch protection on `main` and `develop`, required status checks, and
read-only default `GITHUB_TOKEN` permissions.

---

## 6. The consumption tracker

```mermaid
flowchart TB
    subgraph CAPTURE["Capture — measured facts"]
        T["session transcript JSONL<br/>model + usage per turn"]
        HK["track-usage.sh<br/>SubagentStop · Stop"]
        OFF["high-water mark<br/>per session+agent<br/><i>prevents double counting</i>"]
        T --> HK
        OFF <--> HK
    end

    HK --> L[("usage.jsonl<br/>append-only ledger")]

    subgraph ROW["One ledger row"]
        R["agent · model · ticket · turns<br/>tokens{in,out,cache_r,cache_w}<br/>tools{Bash:31, Edit:12…}<br/>ticket inferred from branch name"]
    end
    L --- ROW

    P[/"pricing.json<br/>$ per Mtok · as_of"/] --> RPT
    L --> RPT["usage-report.py"]
    L --> BG["budget-guard.sh"]

    RPT --> O1["totals · by agent · by model<br/>by ticket · tool histogram"]
    RPT --> O2["⚠ model-policy drift"]
    RPT --> O3["observations<br/>cache churn · retry loops"]
    BG --> O4["75% warn · 100% block"]

    classDef fact fill:#eff6ff,stroke:#2563eb,color:#1e3a5f
    classDef est fill:#fffbeb,stroke:#d97706,color:#78350f
    class T,HK,L,R fact
    class P,O1,O2,O3 est
```

**What is a fact:** token counts and models, read from the transcript.
**What is an estimate:** every dollar figure, computed from a local price table. There is no
billing API to reconcile against. Reports say so and cite the table's `as_of` date.

Ledger row:

```json
{
  "ts": "2026-12-27T23:14:02Z",
  "agent": "fullstack-devops-engineer",
  "model": "claude-sonnet-5-6",
  "ticket": "42",
  "turns": 2,
  "tokens": {"input": 2100, "output": 1950, "cache_write": 8000, "cache_read": 136000},
  "tools": {"Bash": 2, "Edit": 1, "Read": 1}
}
```

Run `/workflow-report` or `./scripts/ai/usage-report.py --period 30d`.

---

## 7. Command reference

| Command | Stage | Agents involved |
|---|---|---|
| `/intake <description>` | → TRIAGED | triage logic, then `ticket-writer` |
| `/refine <n>` | → READY | `ticket-writer` ↔ `ticket-manager` |
| `/plan <n>` | → IN_DEV | `lead-developer` (+ `conversion-engineer`, `security-auditor`) |
| `/implement <n>` | → IN_REVIEW | `fullstack-devops-engineer` |
| `/review <n>` | → MERGED | `lead-developer` + `security-auditor` |
| `/test <n>` | → VERIFIED | `tester` |
| `/release <version>` | → RELEASED | `release-manager` + human |
| `/workflow-report [period]` | — | reads the ledger |
| `/status` | — | `delivery-orchestrator` |

---

## 8. Verifying the guardrails

The hooks are plain scripts with JSON on stdin, so they are testable without running an agent:

```bash
printf '{"tool_input":{"command":"git push --force origin develop"}}' \
  | .claude/hooks/guard-git.sh; echo "exit=$?"   # expect 2

printf '{"tool_name":"Edit","tool_input":{"file_path":".github/workflows/ci.yml"},"agent_type":"lead-developer"}' \
  | .claude/hooks/guard-pipeline-owner.sh; echo "exit=$?"   # expect 2
```

Exit `2` blocks the call and returns the message to the agent; exit `0` allows it.
Every rule in `.claude/policies/guardrails.md` was verified this way before being committed.

---

## 9. Running it

`/deliver <n>` invokes the agents through the Agent tool. Two things to know before the first run:

1. **Agents load at Claude Code startup.** Adding or editing a file in `.claude/agents/` does not
   register it in a running session — the docs are explicit: *"If Claude can't find the new
   subagent, restart Claude Code and try again."* Skills and commands reload; agents do not. If
   `/deliver` reports `Agent type 'ticket-writer' not found`, restart rather than debugging the
   definition.
2. **A malformed definition fails at delegation time**, which is the worst moment to find out —
   mid-ticket, with the pipeline stalled. In particular an unresolvable tool name stops the
   subagent launching. `./scripts/validate-agents.py` checks required fields, name constraints,
   model aliases, tool resolvability and model-policy coverage; CI runs it on every push.

## 10. Known limits

Stated plainly, so nobody discovers them at a bad moment.

1. **Cost is an estimate.** No billing API; the price table is maintained by hand.
2. **Attribution depends on reading the right transcript.** On `SubagentStop` the hook must read
   `agent_transcript_path`, not `transcript_path` — the latter is the main session's. Getting this
   wrong charges every subagent for the orchestrator's turns and is invisible until you notice
   several agents reporting identical figures. Any ledger row written before 2027-01-01 is
   unreliable for per-agent breakdown; totals were also inflated by re-counting.
8. **Agent attribution depends on the hook payload's `agent_type`.** It is present only when the
   hook fires inside a subagent or the session was started with `--agent`; in the main session it
   is absent and the row is attributed to `main-session` rather than being dropped. The field name
   matters: an earlier version read `agent_name`, which does not exist, and silently attributed
   everything to the main session while the pipeline-owner guard admitted every agent.
3. **Ticket attribution comes from the branch name.** Work on `develop` or a detached HEAD has a
   `null` ticket and appears only in the totals.
4. **`guard-pipeline-owner` binds agents, not humans.** The human can always edit workflows; the
   GitHub-side control for that is branch protection and `CODEOWNERS`.
5. **The budget guard blocks new spawns, not running work.** A single very long agent run can
   overshoot the ceiling before the next check.
6. **Loop breakers are counted, not enforced.** No hook can block a fourth review round, because
   nothing in a tool call identifies it as one. `/status` computes the real counts from GitHub
   (`CHANGES_REQUESTED` reviews per PR, REJECTED verdicts per issue) so the number is a fact
   rather than an agent's recollection — but acting on it is still a judgment the orchestrator
   and the human make. Treat this as a tripwire, not a wall.
7. **The transcript lags.** Claude Code writes it asynchronously, so a `Stop` hook may not see the
   turn that just ended. The per-session high-water mark means a missed turn is picked up by the
   next hook firing — except for the final turn of a session, whose usage can be lost. Totals are
   therefore a slight undercount, never an overcount.
