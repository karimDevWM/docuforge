---
description: Review the PR for a ticket — code review plus independent security audit
argument-hint: <issue-number>
allowed-tools: Read, Grep, Glob, Bash
---

Review the pull request for issue **#$1**.

Find it: `gh api "repos/karimDevWM/docuforge/pulls?state=open" --jq '.[] | select(.title|contains("#$1")) | {number,head:.head.ref}'`

## Two independent reviewers — run both

### 1. `lead-developer`
Review in severity order per CLAUDE.md §8: correctness against the Gherkin criteria → security →
architecture (dependency direction, engine isolation, state-machine ownership) → tests
(regression test present and genuinely failing before the fix) → conventions.

Also verify CI is actually green — read the checks, do not trust the PR body:
```bash
gh api repos/karimDevWM/docuforge/commits/<sha>/check-runs --jq '.check_runs[] | "\(.name): \(.conclusion)"'
```

### 2. `security-auditor` — only if the diff touches uploads, parsing, process invocation,
storage, auth, or dependencies. Load the `owasp-document-review` skill. Read-only; report findings.

## Output

One block per finding:
```
[blocking|non-blocking] <file>:<line> — <what is wrong>
Why it matters: <consequence>
Suggested fix: <concrete change>
```
Then `APPROVE`, `REQUEST CHANGES`, or `COMMENT`.

## Rules

- Approve only when every blocking finding is resolved. **Do not approve to be agreeable.**
- A high/critical security finding with a reachable path blocks the merge, full stop.
- This is review round N of a maximum of **3**. On exceeding 3, stop and escalate to the human
  with a summary of the disagreement — do not start a fourth round.
- Leave the merge to the human. No agent merges.
