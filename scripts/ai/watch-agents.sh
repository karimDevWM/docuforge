#!/usr/bin/env bash
# Follow a Claude Code session and its subagents live: one line per tool call, per agent.
#
#   ./scripts/ai/watch-agents.sh              # newest session of this project
#   ./scripts/ai/watch-agents.sh <session-id> # a specific session
#
# Run it in a second terminal (or tmux pane) next to `claude` while /deliver runs, and you see
# which agent is doing what as it happens, not only the totals /workflow-report gives afterwards.
#
# Read-only. It reads the transcripts Claude Code writes under $CLAUDE_CONFIG_DIR/projects/ and
# writes nothing: not the ledger, not a hook, not a temp file outside its own scratch dir.
# It prints a tool's name and a short target (a command's description, a file path, a search
# pattern), never file contents or tool output: CLAUDE.md rule 7 holds on a terminal too.
set -uo pipefail

config="${CLAUDE_CONFIG_DIR:-$HOME/.claude}"
root=$(git rev-parse --show-toplevel 2>/dev/null || pwd)
# Claude Code names a project's folder after its path, every non-alphanumeric turned into '-'.
project="$config/projects/$(printf '%s' "$root" | sed 's#[^A-Za-z0-9]#-#g')"
[ -d "$project" ] || { echo "no Claude Code transcripts for $root yet (looked in $project)" >&2; exit 1; }

if [ $# -ge 1 ]; then
  session="$1"
else
  # shellcheck disable=SC2012  # transcript names are UUIDs: ls -t is safe and portable here
  newest=$(ls -t "$project"/*.jsonl 2>/dev/null | head -1)
  [ -n "$newest" ] || { echo "no session transcript in $project" >&2; exit 1; }
  session=$(basename "$newest" .jsonl)
fi
main="$project/$session.jsonl"
[ -r "$main" ] || { echo "no transcript for session $session" >&2; exit 1; }

# Per-transcript line offsets live in files, not an associative array: macOS ships bash 3.2.
state=$(mktemp -d)
trap 'rm -rf "$state"' EXIT

if [ -t 1 ]; then bold=$'\033[1m'; dim=$'\033[2m'; off=$'\033[0m'; else bold=""; dim=""; off=""; fi
palette=(31 32 33 34 35 36 91 92 93 94 95 96)
colour() { # stable colour per label
  [ -t 1 ] || return 0
  local n; n=$(printf '%s' "$1" | cksum | awk '{print $1}')
  printf '\033[%sm' "${palette[$((n % ${#palette[@]}))]}"
}

# The subagent's type, when Claude Code recorded it next to the transcript; else its short id.
label_for() {
  local f="$1" id meta t
  id=$(basename "$f" .jsonl)
  meta="${f%.jsonl}.meta.json"
  if [ -r "$meta" ]; then
    t=$(jq -r '.agentType // .agent_type // empty' "$meta" 2>/dev/null)
    [ -n "$t" ] && { printf '%s' "$t"; return; }
  fi
  printf '%s' "${id:0:13}"
}

# One line per tool_use. `fromjson?` skips a line being written as we read it.
render() {
  jq -R -r '
    fromjson? | select(.type == "assistant") as $m
    | $m.message.content[]? | select(.type == "tool_use")
    | [ (($m.timestamp // "")[11:19]),
        .name,
        ( if .name == "Agent" or .name == "Task" then
            "-> \(.input.subagent_type // "general-purpose"): \(.input.description // "")"
          elif (.input.description // "") != "" then .input.description
          elif .input.file_path then .input.file_path
          elif .input.pattern then .input.pattern
          elif .input.url then .input.url
          elif .input.command then (.input.command | gsub("\n"; " ") | .[0:70])
          else "" end ) ]
    | @tsv'
}

follow() { # transcript label
  local f="$1" label="$2" key seen total c
  key="$state/$(printf '%s' "$f" | cksum | awk '{print $1}')"
  if [ ! -e "$key" ]; then
    echo 0 > "$key"
    [ "$label" = "main" ] || printf '%s%s+ agent started: %s%s\n' "$bold" "$(colour "$label")" "$label" "$off"
  fi
  seen=$(cat "$key"); total=$(wc -l < "$f" | tr -d ' ')
  [ "$total" -gt "$seen" ] || return 0
  c=$(colour "$label")
  sed -n "$((seen + 1)),${total}p" "$f" | render \
    | while IFS=$'\t' read -r ts tool target; do
        printf '%s%s%s %s%-22s%s %-10s %s\n' "$dim" "$ts" "$off" "$c" "$label" "$off" "$tool" "$target"
      done
  echo "$total" > "$key"
}

echo "${bold}watching session $session${off}  ${dim}(Ctrl-C to stop)${off}"
while :; do
  follow "$main" main
  for f in "$project/$session"/subagents/*.jsonl; do
    [ -r "$f" ] || continue
    follow "$f" "$(label_for "$f")"
  done
  sleep 1
done
