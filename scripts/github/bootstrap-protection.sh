#!/usr/bin/env bash
# Apply branch protection to main and develop.
#
# RUN THIS FROM YOUR OWN MACHINE. A Claude Code cloud session has admin on the repository but its
# proxy refuses branch-protection and repository-settings writes, so an agent cannot do this step.
#
# Local hooks (.claude/hooks/guard-git.sh) only bind agents working in a checkout. These rules
# bind everyone, including a human in a hurry. Both layers are wanted.
set -euo pipefail
REPO="${REPO:-$(git config --get remote.origin.url | sed -E 's#.*github\.com[:/]+([^/]+/[^/.]+)(\.git)?/?$#\1#')}"

# --- Two settings that will brick a solo repository if you get them wrong -------------------
#
# APPROVALS: GitHub does not let you approve your own pull request. On a repository with one
# human, requiring 1 approval means nothing can ever merge. Default is 0: review is enforced by
# the agent workflow, not by GitHub, until there is a second reviewer. Set APPROVALS=1 the day
# someone else joins.
APPROVALS="${APPROVALS:-0}"
#
# CHECKS: requiring a status check that never reports blocks every merge. No runner has picked up
# a job on this repository since 2026-12-29, and the check names must match job names exactly.
# Default is none; opt in with CHECKS="..." once runs are completing again.
#
# The current job names in .github/workflows/scaffold-checks.yml are:
#   guardrail hooks | shell syntax | json, python and the generated backlog | agent and skill definitions
CHECKS="${CHECKS:-}"

gh auth status >/dev/null 2>&1 || { echo "run: gh auth login"; exit 1; }

if ! gh api "repos/$REPO/branches/develop" >/dev/null 2>&1; then
  echo "Creating develop from main…"
  SHA=$(gh api "repos/$REPO/git/ref/heads/main" --jq .object.sha)
  gh api "repos/$REPO/git/refs" -f ref=refs/heads/develop -f sha="$SHA" >/dev/null
  echo "  created"
fi

protect() {
  local branch=$1
  echo "Protecting $branch…"
  jq -n --argjson approvals "$APPROVALS" --arg checks "$CHECKS" '{
    required_status_checks:
      (if ($checks | length) > 0
       then { strict: true, contexts: ($checks | split(",") | map(select(length > 0))) }
       else null end),
    enforce_admins: false,
    required_pull_request_reviews: {
      required_approving_review_count: $approvals,
      dismiss_stale_reviews: true,
      require_code_owner_reviews: ($approvals > 0)
    },
    restrictions: null,
    required_conversation_resolution: true,
    allow_force_pushes: false,
    allow_deletions: false,
    required_linear_history: false
  }' | gh api "repos/$REPO/branches/$branch/protection" -X PUT --input - >/dev/null
  echo "  PR required · no force-push · no deletion · conversations must resolve · approvals: $APPROVALS"
  [ -z "$CHECKS" ] && echo "  (no required status checks — set CHECKS=... once runners are working)"
}

protect develop
protect main

echo
echo "Making develop the default branch, so PRs target it rather than main…"
gh api "repos/$REPO" -X PATCH -f default_branch=develop >/dev/null && echo "  done"

echo
echo "Setting default workflow permissions to read-only…"
gh api "repos/$REPO/actions/permissions/workflow" -X PUT \
  -f default_workflow_permissions=read \
  -F can_approve_pull_request_reviews=false >/dev/null && echo "  done"

echo
echo "Verify a direct push is refused:"
echo "    git checkout develop && git commit --allow-empty -m probe && git push origin develop"
echo "  It must fail with 'protected branch'. If it succeeds, protection did not apply."
