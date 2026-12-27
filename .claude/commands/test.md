---
description: Execute the agreed test cases against the develop build and report with evidence
argument-hint: <issue-number>
allowed-tools: Read, Grep, Glob, Bash, Write
---

Test issue **#$1** as `tester`, against the `:develop` images — never a local source build.

## Preconditions

- the PR for #$1 is merged into `develop`
- the `develop` CD run has published a new image
- the issue has Gherkin acceptance criteria **and** the developer's handed-over test cases;
  if either is missing, stop and route back

## Environment

```bash
docker compose -f docker-compose.test.yml pull
docker compose -f docker-compose.test.yml up -d
# wait for readiness before testing — do not start against a warming app
until curl -sf localhost:8080/actuator/health/readiness; do sleep 2; done
```

Playwright is pre-installed: `require('playwright')` works from any directory and
`chromium.launch()` needs no options. Never run `playwright install`. Pass `--trace off`;
re-run a single failing test with `--trace on`.

## Coverage

Every Gherkin scenario · the regression scenario · negative paths (oversized, wrong type,
corrupt, empty, password-protected, DOCX renamed to `.pdf`) · a fidelity spot-check on the
affected class · keyboard-only accessibility path · two concurrent jobs and a mid-job refresh.

## Report

Post the report table from the `tester` agent definition as an issue comment. Every PASS cites
observed evidence — a status code, a log excerpt, a screenshot path. **A table of bare PASSes
is rejected.** Fill in "Not tested" honestly.

Verdict `VERIFIED` → label `stage:verified`. `REJECTED` → reopen with the failure detail;
this is test-fix cycle N of a maximum of **2**, then escalate to the human.
