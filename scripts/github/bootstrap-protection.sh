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
# Separate names with a semicolon, NOT a comma: a GitHub job name may itself contain a comma,
# and a required check that does not exist blocks every merge for ever. This script verifies each
# name against checks GitHub has actually reported before applying it.
#
# Current job names in .github/workflows/scaffold-checks.yml:
#   guardrail hooks ; shell syntax ; data and backlog ; agent and skill definitions
# Third-party checks you may also want: SonarCloud Code Analysis
CHECKS="${CHECKS:-}"
#
# ENFORCE_ADMINS: whether the rules bind repository admins too.
#
# Default is now 1. With 0, anyone holding an admin token bypasses protection and GitHub merely
# logs "Bypassed rule violations" -- and that includes an agent using an admin-scoped token, which
# makes "agents never push to main" rest entirely on a local hook that only binds an agent working
# in a checkout that loaded it. Server-side enforcement should not have a hole the size of the
# token the automation already holds.
#
# You are not locking yourself out: protection can always be turned off again from repository
# settings, or by re-running this script with ENFORCE_ADMINS=0.
ENFORCE_ADMINS="${ENFORCE_ADMINS:-1}"

# Probe what we actually need -- admin on this repository -- rather than `gh auth status`,
# which reports a failure in environments where gh authenticates fine from GH_TOKEN.
perms=$(gh api "repos/$REPO" --jq '.permissions.admin' 2>/dev/null || true)
if [ -z "$perms" ]; then
  echo "Cannot read $REPO. Run: gh auth login" >&2
  exit 1
fi
if [ "$perms" != "true" ]; then
  echo "You need admin on $REPO to set branch protection (have: admin=$perms)." >&2
  exit 1
fi

if ! gh api "repos/$REPO/branches/develop" >/dev/null 2>&1; then
  echo "Creating develop from main..."
  SHA=$(gh api "repos/$REPO/git/ref/heads/main" --jq .object.sha)
  gh api "repos/$REPO/git/refs" -f ref=refs/heads/develop -f sha="$SHA" >/dev/null
  echo "  created"
fi

protect() {
  local branch=$1
  echo "Protecting $branch..."
  local enforce=false
  [ "$ENFORCE_ADMINS" = "1" ] && enforce=true
  jq -n --argjson approvals "$APPROVALS" --arg checks "$CHECKS" --argjson enforce "$enforce" '{
    required_status_checks:
      (if ($checks | length) > 0
       then { strict: true, contexts: ($checks | split(";") | map(gsub("^ +| +$"; "")) | map(select(length > 0))) }
       else null end),
    enforce_admins: $enforce,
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
  echo "  PR required | no force-push | no deletion | conversations must resolve | approvals: $APPROVALS | admins bound: $ENFORCE_ADMINS"
  # An `if`, not `[ ... ] && echo`. As the last statement of a function the AND-list's exit status
  # becomes the function's own, so with CHECKS set this returned 1 and `set -e` killed the script
  # after the first branch -- silently, leaving main half-configured with no error printed.
  if [ -z "$CHECKS" ]; then
    echo "  (no required status checks -- set CHECKS=... once runners are working)"
  fi
}

if [ -n "$CHECKS" ]; then
  echo "Verifying every required check has actually reported on develop..."
  reported=$(gh api "repos/$REPO/commits/develop/check-runs" --jq '.check_runs[].name' 2>/dev/null || true)
  missing=0
  while IFS= read -r want; do
    want=$(printf '%s' "$want" | sed 's/^ *//; s/ *$//')
    [ -n "$want" ] || continue
    if printf '%s\n' "$reported" | grep -Fxq "$want"; then
      echo "  ok      $want"
    else
      echo "  MISSING $want"
      missing=1
    fi
  done <<< "$(printf '%s' "$CHECKS" | tr ';' '\n')"
  if [ "$missing" -eq 1 ]; then
    echo
    echo "Refusing to continue: a required check that never reports blocks every merge." >&2
    echo "Checks GitHub has seen on develop:" >&2
    printf '  %s\n' "$reported" >&2
    exit 1
  fi
  echo
fi

protect develop
protect main

echo
echo "Making develop the default branch, so PRs target it rather than main..."
gh api "repos/$REPO" -X PATCH -f default_branch=develop >/dev/null && echo "  done"

echo
echo "Setting default workflow permissions to read-only..."
gh api "repos/$REPO/actions/permissions/workflow" -X PUT \
  -f default_workflow_permissions=read \
  -F can_approve_pull_request_reviews=false >/dev/null && echo "  done"

echo
echo "Verify a direct push is refused:"
echo "    git checkout develop && git commit --allow-empty -m probe && git push origin develop"
if [ "$ENFORCE_ADMINS" = "1" ]; then
  echo "  It must fail with 'protected branch'."
else
  echo "  With ENFORCE_ADMINS=0 an admin is EXEMPT: the push succeeds and GitHub prints"
  echo "  'Bypassed rule violations'. That message means protection applied and let you"
  echo "  through -- not that it failed. A non-admin is refused."
fi
