#!/usr/bin/env bash
# SubagentStop | Stop -- append one ledger row per agent run to .claude/metrics/usage.jsonl
#
# WHAT IS REAL: every assistant turn in the transcript carries `model` and a `usage` object
# (input, output, cache_creation, cache_read). Those are measured facts.
# WHAT IS NOT: cost. There is no billing API to reconcile against; cost is computed later by
# scripts/ai/usage-report.py from .claude/metrics/pricing.json and is always an ESTIMATE.
set -uo pipefail

input=$(cat)
session=$(printf '%s' "$input" | jq -r '.session_id // "unknown"')
event=$(printf '%s'   "$input" | jq -r '.hook_event_name // "Stop"')
cwd=$(printf '%s'     "$input" | jq -r '.cwd // "."')
agent_id=$(printf '%s' "$input" | jq -r '.agent_id // ""')
agent=$(printf '%s'   "$input" | jq -r '.agent_type // ""')

# WHICH TRANSCRIPT TO READ -- this is the whole correctness of the ledger.
#
# From the Claude Code hooks reference: "The transcript_path is the main session's transcript,
# while agent_transcript_path is the subagent's own transcript stored in a nested subagents/
# folder."
#
# Reading transcript_path on SubagentStop therefore charged every subagent for the MAIN
# session's turns. Because the high-water mark was keyed per agent name, each agent
# independently re-counted the same main transcript from its own offset -- which is why three
# different agents reported byte-identical token figures and the orchestrator's own tool calls
# were attributed to security-auditor.
#
# There is deliberately NO fallback to transcript_path here. That fallback was the bug: a
# missing agent transcript must produce no row, not a wrong one.
if [ "$event" = "SubagentStop" ]; then
  transcript=$(printf '%s' "$input" | jq -r '.agent_transcript_path // ""')
  # Claude Code fires SubagentStop for its own internal agents too (prompt suggestions, /btw),
  # where agent_type is the session's own agent name or empty. Label those rather than letting
  # them masquerade as main-session work.
  [ -n "$agent" ] || agent="internal-agent"
else
  transcript=$(printf '%s' "$input" | jq -r '.transcript_path // ""')
  [ -n "$agent" ] || agent="main-session"
fi

[ -n "$transcript" ] && [ -r "$transcript" ] || exit 0

root="$cwd"
while [ "$root" != "/" ] && [ ! -d "$root/.claude" ]; do root=$(dirname "$root"); done
ledger="$root/.claude/metrics/usage.jsonl"
mkdir -p "$(dirname "$ledger")" || exit 0

# Attribute to a ticket via the branch name: feature/42-slug -> 42
ticket=$(git -C "$root" rev-parse --abbrev-ref HEAD 2>/dev/null \
         | sed -nE 's#^(feature|fix|chore)/([0-9]+)-.*#\2#p')
[ -n "$ticket" ] || ticket=null

# Only count turns we have not already billed, using a per-session high-water mark.
# Key the mark on the TRANSCRIPT, not the agent name. Each subagent has its own transcript, so
# a per-agent key made several agents keep independent offsets into one shared file.
# sha256, not sha1. The hash only names a file -- there is nothing sensitive about it -- but
# static analysis flags SHA-1 wherever it appears, and arguing context with a scanner costs more
# than the one-word change.
#
# The key must never come out empty. A missing hasher makes the pipeline print nothing, every
# transcript then shares `.offset-`, and one transcript's offset silently swallows another's
# rows. So try each hasher in turn, accept only output of the expected shape, and fall back to
# cksum, which POSIX requires. If even that fails, write no row -- same rule as above.
path_key() {
  local h k
  for h in "sha256sum" "shasum -a 256" "openssl dgst -sha256 -r"; do
    k=$(printf '%s' "$1" | $h 2>/dev/null | cut -c1-16)
    [[ "$k" =~ ^[0-9a-f]{16}$ ]] && { printf '%s' "$k"; return 0; }
  done
  k=$(printf '%s' "$1" | cksum 2>/dev/null | awk '{print "ck" $1 "-" $2}')
  [[ "$k" =~ ^ck[0-9]+-[0-9]+$ ]] && { printf '%s' "$k"; return 0; }
  return 1
}
key=$(path_key "$transcript") || exit 0
mark="$root/.claude/metrics/.offset-$key"
seen=0; [ -r "$mark" ] && seen=$(cat "$mark" 2>/dev/null || echo 0)
total=$(wc -l < "$transcript" 2>/dev/null || echo 0)
[ "$total" -gt "$seen" ] || exit 0

rows=$(tail -n +"$((seen + 1))" "$transcript" 2>/dev/null)
printf '%s' "$total" > "$mark"

printf '%s\n' "$rows" | jq -c -s \
  --arg ts     "$(date -u +%Y-%m-%dT%H:%M:%SZ)" \
  --arg sess   "$session" \
  --arg agent  "$agent" \
  --arg agentid "$agent_id" \
  --arg event  "$event" \
  --arg ticket "$ticket" '
  [ .[] | select(.type == "assistant") | .message ] as $turns
  | ($turns | map(select(.usage != null))) as $used
  | if ($used | length) == 0 then empty else
    {
      ts:         $ts,
      session_id: $sess,
      agent:      $agent,
      agent_id:   (if $agentid == "" then null else $agentid end),
      event:      $event,
      ticket:     (if $ticket == "null" then null else $ticket end),
      model:      ($used | map(.model) | map(select(. != null)) | (last // "unknown")),
      models:     ($used | map(.model) | map(select(. != null)) | unique),
      turns:      ($used | length),
      tokens: {
        input:       ($used | map(.usage.input_tokens                // 0) | add),
        output:      ($used | map(.usage.output_tokens               // 0) | add),
        cache_write: ($used | map(.usage.cache_creation_input_tokens // 0) | add),
        cache_read:  ($used | map(.usage.cache_read_input_tokens     // 0) | add)
      },
      tools: ( [ $turns[] | (.content // []) | .[]? | select(.type == "tool_use") | .name ]
               | group_by(.) | map({key: .[0], value: length}) | from_entries )
    }
  end' >> "$ledger" 2>/dev/null

exit 0
