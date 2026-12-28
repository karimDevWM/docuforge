#!/usr/bin/env bash
# Apply branch protection to main and develop.
#
# RUN THIS LOCALLY, not from a Claude Code cloud session: it needs an admin-scoped token.
#
# Local hooks (.claude/hooks/guard-git.sh) only bind agents working in this checkout.
# These rules bind everyone, including a human in a hurry. Both layers are wanted.
set -euo pipefail
REPO="${REPO:-$(git config --get remote.origin.url | sed -E 's#.*github\.com[:/]+([^/]+/[^/.]+)(\.git)?/?$#\1#')}"

gh auth status >/dev/null 2>&1 || { echo "run: gh auth login"; exit 1; }

# develop must exist before it can be protected
if ! gh api "repos/$REPO/branches/develop" >/dev/null 2>&1; then
  echo "Creating develop from main…"
  SHA=$(gh api "repos/$REPO/git/ref/heads/main" --jq .object.sha)
  gh api "repos/$REPO/git/refs" -f ref=refs/heads/develop -f sha="$SHA" >/dev/null
  echo "  created"
fi

protect() { # branch  required-approvals  comma-separated-checks
  local branch=$1 approvals=$2 checks=$3
  echo "Protecting $branch…"
  jq -n --argjson approvals "$approvals" --arg checks "$checks" '{
    required_status_checks: {
      strict: true,
      contexts: ($checks | split(",") | map(select(length > 0)))
    },
    enforce_admins: false,
    required_pull_request_reviews: {
      required_approving_review_count: $approvals,
      dismiss_stale_reviews: true,
      require_code_owner_reviews: true
    },
    restrictions: null,
    required_conversation_resolution: true,
    allow_force_pushes: false,
    allow_deletions: false,
    required_linear_history: false
  }' | gh api "repos/$REPO/branches/$branch/protection" -X PUT --input - >/dev/null
  echo "  protected: PR required, no force-push, no deletion, $approvals approval(s)"
}

CHECKS="backend / build-and-test,frontend / build-and-test,security / dependency-check,security / codeql"
protect develop 1 "$CHECKS"
protect main    1 "$CHECKS"

echo
echo "Setting default workflow permissions to read-only…"
gh api "repos/$REPO/actions/permissions/workflow" -X PUT \
  -f default_workflow_permissions=read \
  -F can_approve_pull_request_reviews=false >/dev/null
echo "  done"

echo
echo "Setting develop as the default branch for PRs…"
gh api "repos/$REPO" -X PATCH -f default_branch=develop >/dev/null && echo "  done"
echo
echo "Remaining manual step: in Settings → Branches, confirm the required checks appear"
echo "once CI has run at least once (GitHub only lists checks it has seen)."
