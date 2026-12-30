# Proposals

Where `client-simulator` writes, and the **only** thing it may produce. It has no authority to
create GitHub issues — that belongs to `ticket-writer`, and only from a proposal the human has
marked `status: approved`.

At most **5** proposals may sit at `status: pending` at once. The limit exists so an agent
cannot fill the backlog with plausible work nobody asked for.

```
PROP-<slug>.md
---
id: PROP-<slug>
kind: feature | bug | ux-feedback
status: pending | approved | rejected
raised: YYYY-MM-DD
---
```

Fictional documents only. Never a real person's data, and never a real contract, CV or invoice.
