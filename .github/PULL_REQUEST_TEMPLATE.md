## What and why

Closes #

<!-- What a user can now do, or what stopped being broken. Not a list of commits. -->

## How

<!-- The approach, in a few sentences. Name the classes and packages a reviewer should start
     from. If you rejected an alternative, say which and why. -->

## Acceptance criteria

<!-- Tick each criterion from the issue and say how it is demonstrated. -->

- [ ]

## Testing

- [ ] `cd backend && ./mvnw verify` green locally — paste the summary line
- [ ] `cd frontend && npm run lint && npm run test && npm run build` green locally
- [ ] Regression test added **and seen to fail before the fix** (bug fixes only)
- [ ] Fidelity benchmark run, per-class delta below (conversion changes only)

<!-- Fidelity table, if the change touches a conversion engine. A negative delta belongs in
     the PR TITLE, not buried here. -->

## Security impact

<!-- Which threats from .claude/skills/owasp-document-review/SKILL.md does this touch?
     "None, and here is why" is a valid answer. Never leave this blank. -->

## Checklist

- [ ] Branch is `feature/<issue>-<slug>` or `fix/<issue>-<slug>`, off `develop`
- [ ] Conventional Commits, each referencing the issue
- [ ] I have commented inline on every non-obvious hunk of this PR
- [ ] Docs updated (README / OpenAPI / ADR) if behaviour or decisions changed
- [ ] No secret, credential or `.env` is in this diff
- [ ] No CI gate was weakened to make this pass

---

<sub>Reviewed by `lead-developer`; `security-auditor` as well if this touches uploads, parsing,
process invocation, storage, auth or dependencies. Max 3 review rounds, then escalate.
The author does not merge.</sub>
