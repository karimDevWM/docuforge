#!/usr/bin/env bash
# PreToolUse(Write|Edit) -- only fullstack-devops-engineer may edit CI/CD workflows.
# This enforces the separation in CLAUDE.md section 8: lead-developer SPECIFIES gates,
# the engineer IMPLEMENTS them, and the lead reviews the result. A reviewer who can
# silently rewrite the gate they are reviewing is not a reviewer.
set -uo pipefail
input=$(cat)
path=$(printf '%s' "$input" | jq -r '.tool_input.file_path // ""')
# The hook payload names this `agent_type` (Claude Code common input fields). It is present
# when the hook fires inside a subagent or the session was started with --agent, and ABSENT in
# the main session. An earlier version read `.agent_name`, which does not exist -- so this guard
# saw "" for every agent and allowed all of them. It failed open, silently, which is the worst
# way for a guardrail to be wrong.
agent=$(printf '%s' "$input" | jq -r '.agent_type // ""')

case "$path" in
  *.github/workflows/*) ;;
  *) exit 0 ;;
esac

case "$agent" in
  fullstack-devops-engineer|"")  # "" = the main session / the human, who may always edit
      exit 0 ;;
  *)
      printf 'BLOCKED by guard-pipeline-owner: agent "%s" may not edit %s.\n\nOnly fullstack-devops-engineer implements pipeline YAML (CLAUDE.md section 8).\nSpecify the required gate and hand it over instead.\n' "$agent" "$path" >&2
      exit 2 ;;
esac
