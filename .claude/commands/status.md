---
description: Show the current stage of every open ticket and what to run next
allowed-tools: Read, Bash
---

Report the state of the delivery pipeline as `delivery-orchestrator`.

```bash
gh api "repos/{owner}/{repo}/issues?state=open&per_page=100" \
  --jq '.[] | select(.pull_request|not) | {n:.number, t:.title, labels:[.labels[].name]}'
gh api "repos/{owner}/{repo}/pulls?state=open" --jq '.[] | {n:.number,t:.title,draft:.draft}'
```

Group open tickets by `stage:*` and show, per stage, the next actor and command.

## Loop breakers — compute these, do not estimate them

A review round is one `CHANGES_REQUESTED` review on the PR. Count them from GitHub rather than
from memory; an agent's recollection of how many rounds it has had is exactly the thing a loop
breaker cannot rely on.

```bash
for pr in $(gh api "repos/{owner}/{repo}/pulls?state=open" --jq '.[].number'); do
  rounds=$(gh api "repos/{owner}/{repo}/pulls/$pr/reviews" \
            --jq '[.[] | select(.state == "CHANGES_REQUESTED")] | length')
  echo "PR #$pr: $rounds review round(s) of a maximum of 3"
done
```

Test-fix cycles are counted the same way, from `tester` report comments on the issue:

```bash
gh api "repos/{owner}/{repo}/issues/<n>/comments" \
  --jq '[.[] | select(.body | contains("**Verdict:** REJECTED"))] | length'
```

Then flag, explicitly:
- tickets in `in-dev` beyond the WIP limit of 3
- any PR at **3 or more** `CHANGES_REQUESTED` reviews → **stop and escalate to the human**
- any ticket at **2 or more** REJECTED test reports → **stop and escalate**
- tickets labelled `stage:ready` with an unmet Definition of Ready box
- tickets carrying zero or more than one `stage:` label — the stage machine is then ambiguous
- tickets with no activity for more than 7 days

End with a single recommended next command.
