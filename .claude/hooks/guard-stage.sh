#!/usr/bin/env bash
# PreToolUse(Bash) -- a ticket may not jump a stage.
#
# The stage machine was advisory until now, and it showed: #5 went triaged -> in-review without
# ever being planned or implemented under the workflow, and nothing noticed. A label is just a
# string, so the machine is only real if something refuses an illegal one.
set -uo pipefail
input=$(cat)
cmd=$(printf '%s' "$input" | jq -r '.tool_input.command // ""')
n=$(printf '%s' "$cmd" | tr -s '[:space:]' ' ')

# Only interested in adding a stage label.
printf '%s' "$n" | grep -q 'labels\[\]=stage:' || exit 0
printf '%s' "$n" | grep -qE '(-X +POST|--method +POST)' || exit 0

deny() {
  printf 'BLOCKED by guard-stage: %s\n\nThe order is proposed -> triaged -> ready -> in-dev -> in-review -> merged -> in-test -> verified -> released.\nRun the missing stage, or ask the human to override.\n' "$1" >&2
  exit 2
}

next=$(printf '%s' "$n" | grep -oE 'labels\[\]=stage:[a-z-]+' | head -1 | sed 's/.*stage://')
issue=$(printf '%s' "$n" | grep -oE 'issues/[0-9]+' | head -1 | grep -oE '[0-9]+')
[ -n "$next" ] && [ -n "$issue" ] || exit 0
command -v gh >/dev/null 2>&1 || exit 0

order="proposed triaged ready in-dev in-review merged in-test verified released"
index_of() { local i=0 s; for s in $order; do [ "$s" = "$1" ] && { echo "$i"; return; }; i=$((i+1)); done; echo -1; }

to=$(index_of "$next")
[ "$to" -ge 0 ] || deny "'stage:$next' is not a known stage."

current=$(gh api "repos/{owner}/{repo}/issues/$issue" \
           --jq '[.labels[].name | select(startswith("stage:"))] | .[0] // ""' 2>/dev/null | sed 's/^stage://')

# No stage yet: only the first two are reachable.
if [ -z "$current" ]; then
  [ "$to" -le 1 ] || deny "issue #$issue has no stage yet, so it cannot start at 'stage:$next'."
  exit 0
fi

from=$(index_of "$current")
[ "$from" -ge 0 ] || exit 0

if [ "$to" -eq "$((from + 1))" ] || [ "$to" -lt "$from" ]; then
  # forward by one, or back for rework -- both legitimate
  echo "guard-stage: #$issue $current -> $next"
  exit 0
fi
[ "$to" -eq "$from" ] && exit 0

deny "issue #$issue is at 'stage:$current'; moving to 'stage:$next' skips $(( to - from - 1 )) stage(s)."
