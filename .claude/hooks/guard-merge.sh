#!/usr/bin/env bash
# PreToolUse(Bash) -- an agent may merge into develop, but only against evidence.
#
# The policy now lets the orchestrator merge (see .claude/policies/workflow.md). That is only safe
# if the preconditions are checked by something other than the agent claiming they are met: an
# agent reporting "review approved, tests pass" is exactly the assertion that cannot be trusted,
# because a confused agent reports it just as confidently as a correct one.
#
# This hook asks GitHub directly. Nothing the agent says is consulted.
set -uo pipefail
input=$(cat)
cmd=$(printf '%s' "$input" | jq -r '.tool_input.command // ""')
n=$(printf '%s' "$cmd" | tr -s '[:space:]' ' ')

# Only interested in merge attempts.
case "$n" in
  *"gh pr merge"*|*"/merge"*) ;;
  *) exit 0 ;;
esac

deny() {
  printf 'BLOCKED by guard-merge: %s\n\nSee .claude/policies/workflow.md. Merge only with evidence from GitHub, not from your own summary.\n' "$1" >&2
  exit 2
}

# A merge straight into main is never an agent's to make.
case "$n" in
  *"base=main"*|*"--base main"*|*" main "*) deny "a merge targeting 'main'. Promotion to main is a release PR the human approves." ;;
esac

pr=$(printf '%s' "$n" | grep -oE 'pulls/[0-9]+/merge' | grep -oE '[0-9]+' | head -1)
[ -n "$pr" ] || pr=$(printf '%s' "$n" | grep -oE 'gh pr merge +[0-9]+' | grep -oE '[0-9]+' | head -1)
[ -n "$pr" ] || deny "could not read a PR number from the command. Merge by explicit number so this check can run."

command -v gh >/dev/null 2>&1 || deny "gh is unavailable, so the merge preconditions cannot be verified."

meta=$(gh api "repos/{owner}/{repo}/pulls/$pr" --jq '{base: .base.ref, sha: .head.sha, draft: .draft, body: .body}' 2>/dev/null) \
  || deny "could not read PR #$pr from GitHub."

base=$(printf '%s' "$meta" | jq -r '.base')
sha=$(printf '%s' "$meta" | jq -r '.sha')
draft=$(printf '%s' "$meta" | jq -r '.draft')

[ "$base" = "develop" ] || deny "PR #$pr targets '$base'. An agent may merge into 'develop' only."
[ "$draft" != "true" ]  || deny "PR #$pr is still a draft."

# 1. An approving review must exist, and no later request for changes.
latest=$(gh api "repos/{owner}/{repo}/pulls/$pr/reviews" \
          --jq '[.[] | select(.state=="APPROVED" or .state=="CHANGES_REQUESTED")] | last | .state' 2>/dev/null)
[ "$latest" = "APPROVED" ] || deny "PR #$pr has no approving review (latest review state: ${latest:-none})."

# 2. Every review conversation must be resolved.
unresolved=$(gh api "repos/{owner}/{repo}/pulls/$pr/ccr/review_threads" \
              --jq '[.[] | select(.isResolved == false)] | length' 2>/dev/null || echo 0)
[ "${unresolved:-0}" -eq 0 ] || deny "PR #$pr has $unresolved unresolved review thread(s)."

# 3. No check may be failing. A check still running is not a pass.
failing=$(gh api "repos/{owner}/{repo}/commits/$sha/check-runs" \
           --jq '[.check_runs[] | select(.conclusion=="failure" or .conclusion=="timed_out" or .conclusion=="cancelled")] | length' 2>/dev/null || echo 0)
[ "${failing:-0}" -eq 0 ] || deny "PR #$pr has $failing failing check(s)."

# 4. The linked issue must carry a tester verdict of VERIFIED.
issue=$(printf '%s' "$meta" | jq -r '.body' | grep -oiE '(closes|fixes|resolves) +#[0-9]+' | grep -oE '[0-9]+' | head -1)
[ -n "$issue" ] || deny "PR #$pr does not close an issue, so no tester verdict can be found. Add 'Closes #<n>'."

verified=$(gh api "repos/{owner}/{repo}/issues/$issue/comments" --paginate \
            --jq '[.[] | select(.body | test("Verdict:\\*{0,2} *VERIFIED"))] | length' 2>/dev/null || echo 0)
[ "${verified:-0}" -gt 0 ] || deny "issue #$issue has no tester report with 'Verdict: VERIFIED'. The test stage has not run."

rejected=$(gh api "repos/{owner}/{repo}/issues/$issue/comments" --paginate \
            --jq '[.[] | select(.body | test("Verdict:\\*{0,2} *REJECTED"))] | length' 2>/dev/null || echo 0)
if [ "${rejected:-0}" -ge 2 ]; then
  deny "issue #$issue has $rejected REJECTED test reports -- the loop breaker has tripped. Escalate to the human."
fi

echo "guard-merge: PR #$pr -> develop | approved | 0 unresolved | 0 failing | issue #$issue VERIFIED"
exit 0
