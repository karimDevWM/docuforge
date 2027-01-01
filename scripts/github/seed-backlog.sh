#!/usr/bin/env bash
# Create one GitHub issue per ticket in backlog.json, with body, labels and milestone.
# Idempotent by title: an existing open or closed issue with the same title is skipped.
# Needs only repo scope, so it runs from a Claude Code cloud session.
#
#   ./seed-backlog.sh            create the issues
#   ./seed-backlog.sh --dry-run  print what would be created
set -euo pipefail
REPO="${REPO:-$(git config --get remote.origin.url | sed -E 's#.*github\.com[:/]+([^/]+/[^/.]+)(\.git)?/?$#\1#')}"
DRY="${1:-}"
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

python3 - "$REPO" "$DRY" "$HERE" <<'PY'
import json, pathlib, subprocess, sys, time

repo, dry = sys.argv[1], sys.argv[2] == "--dry-run"
here = pathlib.Path(sys.argv[3])          # passed in: __file__ is "<stdin>" in a heredoc
data = json.loads((here / "backlog.json").read_text())

def gh(*args, **kw):
    r = subprocess.run(["gh", *args], capture_output=True, text=True, **kw)
    if r.returncode:
        raise SystemExit(f"gh failed: {' '.join(args[:3])}\n{r.stderr.strip()}")
    return r.stdout

print("Reading existing issues...")
existing, page = {}, 1
while True:
    batch = json.loads(gh("api", f"repos/{repo}/issues?state=all&per_page=100&page={page}") or "[]")
    if not batch:
        break
    for i in batch:
        if "pull_request" not in i:
            existing[i["title"].strip()] = i["number"]
    page += 1
print(f"  {len(existing)} issue(s) already present\n")

milestones = {m["title"]: m["number"] for m in json.loads(
    gh("api", f"repos/{repo}/milestones?state=all&per_page=100") or "[]")}
epics = {e["id"]: e for e in data["epics"]}

created = skipped = 0
for t in data["tickets"]:
    epic = epics[t["epic"]]
    title = f"[{t['epic']}] {t['title']}"
    if title in existing:
        print(f"  skip     #{existing[title]}  {title}")
        skipped += 1
        continue

    body = f"""## Context

**Epic {t['epic']} -- {epic['title']}**: {epic['goal']}

## Problem / Need

{t['problem']}

## Acceptance criteria

Written as scenarios so a tester with no access to the source can decide PASS or FAIL.
Refine into full Given/When/Then with the `gherkin-acceptance-criteria` skill before this
ticket leaves `stage:ready`.

{chr(10).join('- [ ] ' + a for a in t['ac'])}

## Out of scope

Anything not listed above. If this ticket needs an "and", split it (CLAUDE.md section 7).

## Security impact

{'See the threat table in `.claude/skills/owasp-document-review/SKILL.md`. This ticket implements or touches a named control -- `security-auditor` review is **required** before merge.' if t['type'] == 'security' or t['area'] == 'security' else 'To be assessed during `/refine`. State it explicitly, even if none.'}

## Notes

- Definition of Ready and Definition of Done: `CLAUDE.md` section 7
- Workflow: `/refine {{n}}` -> `/plan {{n}}` -> `/implement {{n}}` -> `/review {{n}}` -> `/test {{n}}`
"""
    if t.get("status") == "done":
        body += "\n> **Already delivered** in the initial scaffold commit. Kept for backlog completeness and traceability; close after verification.\n"

    labels = [f"type:{t['type']}", f"area:{t['area']}",
              f"priority:{t['priority']}", f"effort:{t['effort']}",
              f"epic:{t['epic']}", "stage:triaged"]

    if dry:
        print(f"  WOULD   {title}\n          {', '.join(labels)}")
        created += 1
        continue

    args = ["api", f"repos/{repo}/issues", "-f", f"title={title}", "-f", f"body={body}"]
    for l in labels:
        args += ["-f", f"labels[]={l}"]
    ms = milestones.get(f"{t['epic']} -- {epic['title']}")
    if ms:
        args += ["-F", f"milestone={ms}"]
    num = json.loads(gh(*args))["number"]
    print(f"  created  #{num}  {title}")
    created += 1
    time.sleep(0.6)   # stay well under the secondary rate limit

print(f"\n{'Would create' if dry else 'Created'} {created}, skipped {skipped}.")
if not dry:
    print("Next: ./scripts/github/bootstrap-board.sh  (run locally -- needs GraphQL)")
PY
