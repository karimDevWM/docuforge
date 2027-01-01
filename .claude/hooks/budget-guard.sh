#!/usr/bin/env bash
# PreToolUse(Agent|Task) -- warn at 75% of the per-ticket token ceiling, block new
# subagent spawns past 100%. Work already in flight is never killed.
# Ceiling and rationale: .claude/policies/budget.md
set -uo pipefail

input=$(cat)
cwd=$(printf '%s' "$input" | jq -r '.cwd // "."')

root="$cwd"
while [ "$root" != "/" ] && [ ! -d "$root/.claude" ]; do root=$(dirname "$root"); done
ledger="$root/.claude/metrics/usage.jsonl"
[ -s "$ledger" ] || exit 0

ticket=$(git -C "$root" rev-parse --abbrev-ref HEAD 2>/dev/null \
         | sed -nE 's#^(feature|fix|chore)/([0-9]+)-.*#\2#p')
[ -n "$ticket" ] || exit 0

ceiling=$(jq -r '.per_ticket_token_ceiling // 2000000' "$root/.claude/metrics/pricing.json" 2>/dev/null || echo 2000000)

spent=$(jq -s --arg t "$ticket" '
  [ .[] | select(.ticket == $t)
        | (.tokens.input + .tokens.output + .tokens.cache_write) ] | add // 0' \
  "$ledger" 2>/dev/null || echo 0)

pct=$(( spent * 100 / (ceiling > 0 ? ceiling : 1) ))

if [ "$spent" -ge "$ceiling" ]; then
  printf 'BLOCKED by budget-guard: ticket #%s has consumed %s billable tokens, at or over its ceiling of %s (%s%%).\n\nStop and report to the human rather than spawning more agents.\nRaise the ceiling in .claude/metrics/pricing.json only with the human'"'"'s agreement.\n' \
    "$ticket" "$spent" "$ceiling" "$pct" >&2
  exit 2
fi

if [ "$pct" -ge 75 ]; then
  printf '{"hookSpecificOutput":{"hookEventName":"PreToolUse","additionalContext":"Budget warning: ticket #%s is at %s%% of its token ceiling (%s of %s billable tokens). Prefer finishing over exploring; narrow any subagent brief."}}\n' \
    "$ticket" "$pct" "$spent" "$ceiling"
fi
exit 0
