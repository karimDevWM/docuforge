#!/usr/bin/env bash
# Create the GitHub Project (Kanban) and add every issue to it.
#
# RUN THIS LOCALLY, not from a Claude Code cloud session.
# Projects v2 is GraphQL-only, and cloud sessions are restricted to repository-scoped REST.
# That is why this step is a committed script rather than something an agent did for you:
# reproducible, reviewable, and it runs in ten seconds.
#
# Requires: gh auth login  with scopes  repo, project, read:org
set -euo pipefail
REPO="${REPO:-$(git config --get remote.origin.url | sed -E 's#.*github\.com[:/]+([^/]+/[^/.]+)(\.git)?/?$#\1#')}"
OWNER="${REPO%%/*}"
TITLE="${TITLE:-DocuForge Delivery}"

command -v gh >/dev/null || { echo "gh is not installed"; exit 1; }
gh auth status >/dev/null 2>&1 || { echo "run: gh auth login"; exit 1; }
if ! gh auth status 2>&1 | grep -q "project"; then
  echo "Your token lacks the 'project' scope. Run:"
  echo "    gh auth refresh -s project,read:org"
  exit 1
fi

echo "Creating project '$TITLE' for @$OWNER..."
NUM=$(gh project list --owner "$OWNER" --format json \
      | jq -r --arg t "$TITLE" '.projects[] | select(.title==$t) | .number' | head -1)
if [ -z "$NUM" ]; then
  NUM=$(gh project create --owner "$OWNER" --title "$TITLE" --format json | jq -r .number)
  echo "  created project #$NUM"
else
  echo "  reusing project #$NUM"
fi

field() { # name  comma-separated options
  gh project field-list "$NUM" --owner "$OWNER" --format json \
    | jq -e --arg n "$1" '.fields[] | select(.name==$n)' >/dev/null 2>&1 && {
      echo "  field exists: $1"; return; }
  gh project field-create "$NUM" --owner "$OWNER" --name "$1" \
     --data-type SINGLE_SELECT --single-select-options "$2" >/dev/null
  echo "  field created: $1"
}

# Status mirrors the stage machine in docs/ai-workflow.md
field "Stage"       "Proposed,Triaged,Ready,In dev,In review,Merged,In test,Verified,Released"
field "Priority"    "p0-critical,p1-high,p2-medium,p3-low"
field "Effort"      "xs,s,m,l,xl"
field "Epic"        "E0,E1,E2,E3,E4,E5,E6,E7,E8,E9,E10"
field "Agent owner" "ticket-writer,ticket-manager,lead-developer,security-auditor,conversion-engineer,fullstack-devops-engineer,tester,release-manager"

echo
echo "Adding issues to the board..."
added=0
for n in $(gh issue list --repo "$REPO" --state all --limit 500 --json number --jq '.[].number'); do
  gh project item-add "$NUM" --owner "$OWNER" \
     --url "https://github.com/$REPO/issues/$n" >/dev/null 2>&1 && added=$((added+1)) || true
done
echo "  added/confirmed $added item(s)"

echo
echo "Board ready: https://github.com/users/$OWNER/projects/$NUM"
echo "Set the board view to group by Stage, and add a WIP limit of 3 on 'In dev'."
