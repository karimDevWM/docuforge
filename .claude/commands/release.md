---
description: Promote verified work on develop to a tagged production release
argument-hint: <version, e.g. 1.2.0>
allowed-tools: Read, Grep, Glob, Bash, Edit, Write
---

Prepare release **v$1** as `release-manager`.

## Preconditions — verify each with a command, do not assume

```bash
gh api "repos/karimDevWM/docuforge/issues?labels=stage:verified&state=all" --jq '.[].number'
gh api repos/karimDevWM/docuforge/commits/develop/check-runs --jq '.check_runs[] | "\(.name): \(.conclusion)"'
gh api "repos/karimDevWM/docuforge/issues?labels=type:bug,priority:p0-critical&state=open" --jq 'length'
```

- [ ] `ticket-manager` go, after discussion with `lead-developer`
- [ ] every included ticket is `stage:verified` with a tester report
- [ ] CI green on `develop`, `:develop` image scan clean of high/critical
- [ ] CHANGELOG `Unreleased` complete
- [ ] no open p0/p1 bug against included work

Any box unticked → stop and report. Do not tag "while we wait".

## Steps

1. Confirm the SemVer bump is right (a fidelity regression in a published class is **breaking**).
2. Move `Unreleased` → `## [$1] - <today>` in `CHANGELOG.md`.
3. Open the release PR `develop → main`. **The human approves and merges it** — agents never
   push to `main`.
4. After merge: `git tag -a v$1 -m "<summary>" && git push origin v$1`.
5. Verify the published images and signatures (load the `docker-ghcr-release` skill).
6. Write release notes: capabilities, fixes, per-class fidelity scores, known limitations.
