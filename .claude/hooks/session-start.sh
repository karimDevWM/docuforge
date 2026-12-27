#!/usr/bin/env bash
# SessionStart — put the delivery state in front of the agent before it acts.
set -uo pipefail
echo "=== DocuForge session context ==="
echo "Branch: $(git rev-parse --abbrev-ref HEAD 2>/dev/null || echo 'n/a')"
if command -v gh >/dev/null 2>&1; then
  open=$(gh api "repos/karimDevWM/docuforge/issues?state=open&per_page=100" \
          --jq '[.[] | select(.pull_request|not)] | length' 2>/dev/null || echo '?')
  indev=$(gh api "repos/karimDevWM/docuforge/issues?state=open&labels=stage:in-dev&per_page=100" \
          --jq 'length' 2>/dev/null || echo '?')
  echo "Open tickets: $open   In development: $indev (WIP limit 3)"
fi
ledger=".claude/metrics/usage.jsonl"
if [ -s "$ledger" ]; then
  echo "AI usage rows recorded: $(wc -l < "$ledger")  (run /workflow-report for the breakdown)"
fi
echo "Read CLAUDE.md before acting. Agents never push to main."
