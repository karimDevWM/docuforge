# Workflow policy

Rules that are judgment-bound and therefore cannot be enforced by a hook. Violations are caught
in review, not by an exit code. Enforced rules live in `guardrails.md`.

## Stage machine

```
PROPOSED → TRIAGED → READY → IN_DEV → IN_REVIEW → MERGED → IN_TEST → VERIFIED → RELEASED
```

Tracked by the `stage:*` label. **No stage may be skipped**, however trivial the change looks.
A "quick fix" that bypasses review is exactly how this workflow stops being worth its cost.

## Separation of duties

| Must never be the same actor | Why |
|---|---|
| author and reviewer | an author cannot see their own blind spot |
| pipeline implementer and security auditor | a gate's author will not fail it |
| the actor who verifies and the actor who fixes | confirmation bias |
| the actor who requests a release and the one who approves it | the human approves releases |
| the author of a PR and the actor that merges it | the author is the last to notice their own gap |

## Loop breakers

| Loop | Limit | On exceeding |
|---|---|---|
| review rounds per PR | 3 | stop, escalate to the human with a summary of the disagreement |
| test-fix cycles per ticket | 2 | stop, escalate; the ticket is probably mis-specified |
| open `client-simulator` proposals | 5 pending | the simulator writes nothing further |
| tickets in `in-dev` | 3 | no new ticket starts until one finishes |

Agents will otherwise ping-pong politely and indefinitely. The limits exist because *stopping*
is not a behaviour an agent reaches on its own.

## Authority boundaries

- **The human alone** decides product scope, approves releases, merges to `main`, and raises a
  token ceiling.
- **`ticket-manager` alone** cuts or splits scope and sets final priority and effort.
- **`client-simulator`** produces proposals only, never issues. It has no authority to create work.
- **`delivery-orchestrator` alone** may merge, and only into `develop`, and only with an APPROVE
  from `lead-developer` and a VERIFIED verdict from `tester`. `guard-merge.sh` asks GitHub for
  both rather than trusting the claim — an agent that has lost the thread reports success just as
  confidently as one that has not.
- **No agent** approves its own work, merges a PR it authored, resolves a review thread it did not
  address, or weakens a CI gate to make a build pass.
- **The stage machine is enforced**, not advised: `guard-stage.sh` refuses a label that skips a
  stage. This exists because #5 went `triaged -> in-review` with no plan and no implementation
  stage, and nothing noticed until a human asked.

## Evidence standard

This is the rule that makes the rest trustworthy.

- A test result must quote output from a run that actually happened.
- A security finding must quote the code or the scan line, with a file and line number.
- A fidelity score must come from an executed benchmark, with `report.json` attached.
- A claim that CI is green must come from reading the check runs, not from the PR body.

**A plausible summary of something that was not run is the most damaging output in this
workflow**, because it is indistinguishable from work until production disagrees.

## The recurrence rule

A review finding raised on two different PRs becomes a written convention in `CLAUDE.md`,
proposed by `lead-developer` in its own PR. This is the mechanism by which the workflow gets
cheaper over time instead of relitigating the same argument every sprint.

## Escalation

Stop and ask the human when: a loop breaker trips · two agents disagree on an architectural
decision after one exchange · a security finding is high/critical with a reachable path · the
budget ceiling is reached · acceptance criteria turn out to be wrong mid-implementation.

Escalating early is cheap. Guessing is not.
