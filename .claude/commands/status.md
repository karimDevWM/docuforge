---
description: Show the current stage of every open ticket and what to run next
allowed-tools: Read, Bash
---

Report the state of the delivery pipeline as `delivery-orchestrator`.

```bash
gh api "repos/karimDevWM/docuforge/issues?state=open&per_page=100" \
  --jq '.[] | select(.pull_request|not) | {n:.number, t:.title, labels:[.labels[].name]}'
gh api "repos/karimDevWM/docuforge/pulls?state=open" --jq '.[] | {n:.number,t:.title,draft:.draft}'
```

Group open tickets by `stage:*` and show, per stage, the next actor and command.

Then flag, explicitly:
- tickets in `in-dev` beyond the WIP limit of 3
- PRs past review round 3, or tickets past test-fix cycle 2 → **escalate to the human**
- tickets labelled `stage:ready` with an unmet Definition of Ready box
- tickets with no activity for more than 7 days

End with a single recommended next command.
