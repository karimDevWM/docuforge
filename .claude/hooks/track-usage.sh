#!/usr/bin/env bash
# SubagentStop | Stop -- append one ledger row per agent run to .claude/metrics/usage.jsonl
#
# WHAT IS REAL: every assistant turn in the transcript carries `model` and a `usage` object
# (input, output, cache_creation, cache_read). Those are measured facts.
# WHAT IS NOT: cost. There is no billing API to reconcile against; cost is computed later by
# scripts/ai/usage-report.py from .claude/metrics/pricing.json and is always an ESTIMATE.
set -uo pipefail

input=$(cat)
transcript=$(printf '%s' "$input" | jq -r '.transcript_path // ""')
session=$(printf '%s'    "$input" | jq -r '.session_id // "unknown"')
event=$(printf '%s'      "$input" | jq -r '.hook_event_name // "Stop"')
cwd=$(printf '%s'        "$input" | jq -r '.cwd // "."')
# `agent_type` is the documented field; `agent_name` never existed, so every row was
# previously attributed to "main-session" and per-agent reporting could not work.
agent=$(printf '%s'      "$input" | jq -r '.agent_type // "main-session"')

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
mark="$root/.claude/metrics/.offset-${session}-${agent}"
seen=0; [ -r "$mark" ] && seen=$(cat "$mark" 2>/dev/null || echo 0)
total=$(wc -l < "$transcript" 2>/dev/null || echo 0)
[ "$total" -gt "$seen" ] || exit 0

rows=$(tail -n +"$((seen + 1))" "$transcript" 2>/dev/null)
printf '%s' "$total" > "$mark"

printf '%s\n' "$rows" | jq -c -s \
  --arg ts     "$(date -u +%Y-%m-%dT%H:%M:%SZ)" \
  --arg sess   "$session" \
  --arg agent  "$agent" \
  --arg event  "$event" \
  --arg ticket "$ticket" '
  [ .[] | select(.type == "assistant") | .message ] as $turns
  | ($turns | map(select(.usage != null))) as $used
  | if ($used | length) == 0 then empty else
    {
      ts:         $ts,
      session_id: $sess,
      agent:      $agent,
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
