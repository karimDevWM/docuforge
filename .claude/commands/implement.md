---
description: Implement a planned ticket on a feature branch and open a PR into develop
argument-hint: <issue-number>
allowed-tools: Read, Grep, Glob, Bash, Edit, Write
---

Implement issue **#$1** as `fullstack-devops-engineer`.

## Preconditions — verify, do not assume

- the issue has `stage:in-dev` and an approved plan comment from `lead-developer`
- fewer than 3 tickets are already `stage:in-dev` (WIP limit, CLAUDE.md §8)

## Steps

1. `git checkout develop && git pull && git checkout -b feature/$1-<slug>` (or `fix/$1-<slug>`).
2. **For a bug: write the failing regression test first and watch it fail.** Paste the failure
   output. A fix without a test that failed beforehand is not accepted.
3. Implement against the Gherkin criteria, not the title.
4. Verify locally — both stacks, actually run:
   ```bash
   cd backend  && ./mvnw spotless:apply && ./mvnw verify
   cd frontend && npm run lint && npm run test && npm run build
   ```
   If the ticket touches a conversion engine, also run the fidelity benchmark and report the
   per-class delta (load `conversion-fidelity-benchmark`).
5. Commit with Conventional Commits, referencing `#$1`.
6. `git push -u origin <branch>`, then open the PR into `develop`:
   ```bash
   gh api repos/karimDevWM/docuforge/pulls -f title='<type>(<scope>): <summary> (#$1)' \
     -f head='<branch>' -f base='develop' -f body=@<body-file>
   ```
7. **Comment inline on every non-obvious hunk of your own PR** explaining the reasoning. This is
   required by this project.

## Then

Label `stage:in-review` and hand off to `/review $1`. Do not merge your own PR.
