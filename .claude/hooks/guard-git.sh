#!/usr/bin/env bash
# PreToolUse(Bash) -- blocks destructive or policy-violating git/shell operations.
# Policy is in .claude/policies/guardrails.md. This script is the wall; that file is the reason.
set -uo pipefail
input=$(cat)
cmd=$(printf '%s' "$input" | jq -r '.tool_input.command // ""')

deny() {
  printf 'BLOCKED by guard-git: %s\n\nSee .claude/policies/guardrails.md\n' "$1" >&2
  exit 2
}

# normalise: collapse whitespace so "git   push" is caught too
n=$(printf '%s' "$cmd" | tr -s '[:space:]' ' ')

case "$n" in
  *"git push"*"--force"*|*"git push"*" -f "*|*"git push"*" -f")
      deny "force-push. Shared history is never rewritten in this repository." ;;
esac

# Any push whose refspec targets main
if printf '%s' "$n" | grep -Eq 'git +push[^|;&]*\bmain\b'; then
  deny "push to 'main'. Agents may never push to main; promotion goes through a release PR (CLAUDE.md section 6)."
fi

case "$n" in
  *"git reset --hard"*)       deny "git reset --hard. Use 'git revert' or stash; do not discard work in place." ;;
  *"git clean -"*f*)          deny "git clean -f. It deletes untracked work irreversibly." ;;
  *"git branch -D develop"*|*"git push"*"--delete"*"develop"*|*"git push"*"--delete"*"main"*)
                              deny "deletion of a protected branch." ;;
  *"git commit"*"--no-verify"*|*"git push"*"--no-verify"*)
                              deny "--no-verify. Local gates are not optional." ;;
  *"git tag -d"*|*"git push"*"--delete"*" v"*)
                              deny "deleting a published tag. Supersede it with a new PATCH release." ;;
esac

# rm -rf outside the scratchpad
if printf '%s' "$n" | grep -Eq 'rm +(-[a-zA-Z]* )*-[a-zA-Z]*r[a-zA-Z]*f|rm +(-[a-zA-Z]* )*-[a-zA-Z]*f[a-zA-Z]*r'; then
  case "$n" in
    *"/tmp/claude-"*|*"target/"*|*"node_modules"*|*"dist/"*|*".angular"*) : ;;
    *) deny "recursive force delete outside build output or the scratchpad." ;;
  esac
fi

exit 0
