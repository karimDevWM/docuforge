#!/usr/bin/env bash
# PreToolUse(Write|Edit) — only fullstack-devops-engineer may edit CI/CD workflows.
# This enforces the separation in CLAUDE.md §8: lead-developer SPECIFIES gates,
# the engineer IMPLEMENTS them, and the lead reviews the result. A reviewer who can
# silently rewrite the gate they are reviewing is not a reviewer.
set -uo pipefail
input=$(cat)
path=$(printf '%s' "$input" | jq -r '.tool_input.file_path // ""')
agent=$(printf '%s' "$input" | jq -r '.agent_name // .subagent_type // env.CLAUDE_AGENT_NAME // ""')

case "$path" in
  *.github/workflows/*) ;;
  *) exit 0 ;;
esac

case "$agent" in
  fullstack-devops-engineer|"")  # "" = the main session / the human, who may always edit
      exit 0 ;;
  *)
      printf 'BLOCKED by guard-pipeline-owner: agent "%s" may not edit %s.\n\nOnly fullstack-devops-engineer implements pipeline YAML (CLAUDE.md §8).\nSpecify the required gate and hand it over instead.\n' "$agent" "$path" >&2
      exit 2 ;;
esac
