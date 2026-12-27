#!/usr/bin/env bash
# Create the label taxonomy and the epic milestones. Idempotent: re-running updates in place.
# Needs only repo scope, so it runs from a Claude Code cloud session.
set -euo pipefail
REPO="${REPO:-karimDevWM/docuforge}"

label() { # name colour description
  if gh api "repos/$REPO/labels/$(printf '%s' "$1" | sed 's|/|%2F|g')" >/dev/null 2>&1; then
    gh api "repos/$REPO/labels/$(printf '%s' "$1" | sed 's|/|%2F|g')" -X PATCH \
      -f new_name="$1" -f color="$2" -f description="$3" >/dev/null
    echo "  updated  $1"
  else
    gh api "repos/$REPO/labels" -f name="$1" -f color="$2" -f description="$3" >/dev/null
    echo "  created  $1"
  fi
}

echo "Labels — type"
label "type:feature"  "0E8A16" "New user-visible capability"
label "type:bug"      "D73A4A" "Behaviour contradicts documented or expected behaviour"
label "type:chore"    "FEF2C0" "Maintenance with no user-visible change"
label "type:docs"     "0075CA" "Documentation only"
label "type:security" "B60205" "Security hardening or a vulnerability"
label "type:spike"    "C5DEF5" "Time-boxed investigation; output is knowledge"

echo "Labels — area"
label "area:conversion-docx2pdf" "1D76DB" "DOCX to PDF engine"
label "area:conversion-pdf2docx" "1D76DB" "PDF to editable DOCX engine"
label "area:web-ui"              "5319E7" "Angular frontend"
label "area:api"                 "5319E7" "REST API and contract"
label "area:jobs"                "006B75" "Job model, state machine, execution"
label "area:storage"             "006B75" "File storage and retention"
label "area:security"            "B60205" "Security controls"
label "area:ci-cd"               "BFD4F2" "Pipelines, images, releases"
label "area:observability"       "BFD4F2" "Logs, metrics, health"
label "area:ai-workflow"         "7057FF" "Agents, hooks, guardrails, tracker"

echo "Labels — priority"
label "priority:p0-critical" "B60205" "Data loss, reachable security hole, or app unusable"
label "priority:p1-high"     "D93F0B" "Blocks the roadmap or a core promise"
label "priority:p2-medium"   "FBCA04" "Important, not blocking"
label "priority:p3-low"      "C2E0C6" "Nice to have"

echo "Labels — effort"
label "effort:xs" "EEEEEE" "Up to 2 hours"
label "effort:s"  "DDDDDD" "Up to half a day"
label "effort:m"  "CCCCCC" "Up to 2 days"
label "effort:l"  "BBBBBB" "Up to a week"
label "effort:xl" "AAAAAA" "Too large — must be split before it is ready"

echo "Labels — stage"
for s in proposed triaged ready in-dev in-review merged in-test verified released; do
  label "stage:$s" "E4E669" "Delivery stage: $s"
done

echo "Labels — epic"
python3 - "$REPO" <<'PY'
import json, subprocess, sys, pathlib
repo = sys.argv[1]
data = json.loads((pathlib.Path(__file__).parent / "backlog.json").read_text()) \
    if (pathlib.Path(__file__).parent / "backlog.json").is_file() \
    else json.loads(pathlib.Path("scripts/github/backlog.json").read_text())
for e in data["epics"]:
    name = f"epic:{e['id']}"
    enc = name.replace("/", "%2F")
    exists = subprocess.run(["gh","api",f"repos/{repo}/labels/{enc}"],
                            capture_output=True).returncode == 0
    args = ["-X","PATCH","-f",f"new_name={name}"] if exists else ["-f",f"name={name}"]
    path = f"repos/{repo}/labels/{enc}" if exists else f"repos/{repo}/labels"
    subprocess.run(["gh","api",path,*args,"-f","color=D4C5F9",
                    "-f",f"description={e['title']}"],
                   check=True, capture_output=True)
    print(f"  {'updated' if exists else 'created'}  {name}  {e['title']}")
PY

echo
echo "Milestones (one per epic)"
python3 - "$REPO" <<'PY'
import json, subprocess, sys, pathlib
repo = sys.argv[1]
here = pathlib.Path(__file__).parent
f = here / "backlog.json"
data = json.loads((f if f.is_file() else pathlib.Path("scripts/github/backlog.json")).read_text())
existing = json.loads(subprocess.run(
    ["gh","api",f"repos/{repo}/milestones?state=all&per_page=100"],
    capture_output=True, text=True).stdout or "[]")
by_title = {m["title"]: m["number"] for m in existing}
for e in data["epics"]:
    title = f"{e['id']} — {e['title']}"
    if title in by_title:
        print(f"  exists   {title}")
        continue
    subprocess.run(["gh","api",f"repos/{repo}/milestones",
                    "-f",f"title={title}","-f",f"description={e['goal']}"],
                   check=True, capture_output=True)
    print(f"  created  {title}")
PY
echo
echo "Done. Next: ./scripts/github/seed-backlog.sh"
