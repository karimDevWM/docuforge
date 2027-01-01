#!/usr/bin/env bash
# Verify every guardrail hook blocks what it must and allows normal work.
# A guardrail that is not tested is a guardrail you are merely hoping for.
#
#   ./scripts/test-hooks.sh
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1
H=.claude/hooks
pass=0 fail=0

t() { # description  json-stdin  hook  expected-exit
  printf '  %-48s ' "$1"
  out=$(printf '%s' "$2" | "$H/$3" 2>&1); rc=$?
  if [ "$rc" = "$4" ]; then
    echo "ok"; pass=$((pass+1))
  else
    echo "FAIL (exit $rc, expected $4)"; [ -n "$out" ] && echo "      $out" | head -2
    fail=$((fail+1))
  fi
}

echo "guard-git.sh — blocks"
t "force-push"                 '{"tool_input":{"command":"git push --force origin develop"}}'  guard-git.sh 2
t "push to main"               '{"tool_input":{"command":"git push origin main"}}'             guard-git.sh 2
t "reset --hard"               '{"tool_input":{"command":"git reset --hard HEAD~3"}}'          guard-git.sh 2
t "commit --no-verify"         '{"tool_input":{"command":"git commit --no-verify -m x"}}'      guard-git.sh 2
t "delete develop"             '{"tool_input":{"command":"git branch -D develop"}}'            guard-git.sh 2
t "delete a published tag"     '{"tool_input":{"command":"git tag -d v1.0.0"}}'                guard-git.sh 2
t "rm -rf on source"           '{"tool_input":{"command":"rm -rf backend/src"}}'               guard-git.sh 2
echo "guard-git.sh — allows"
t "push a feature branch"      '{"tool_input":{"command":"git push -u origin feature/7-x"}}'   guard-git.sh 0
t "rm -rf build output"        '{"tool_input":{"command":"rm -rf backend/target/"}}'           guard-git.sh 0
t "ordinary build"             '{"tool_input":{"command":"./mvnw verify"}}'                    guard-git.sh 0

echo "guard-secrets.sh — blocks"
t "writing .env"               '{"tool_name":"Write","tool_input":{"file_path":"backend/.env","content":"X=1"}}' guard-secrets.sh 2
t "writing a private key"      '{"tool_name":"Write","tool_input":{"file_path":"k.pem","content":"x"}}'          guard-secrets.sh 2
t "git add .env"               '{"tool_name":"Bash","tool_input":{"command":"git add backend/.env"}}'            guard-secrets.sh 2
t "GitHub PAT literal"         '{"tool_name":"Write","tool_input":{"file_path":"a.ts","content":"const t=\"ghp_0123456789012345678901234567890123456\""}}' guard-secrets.sh 2
t "AWS access key"             '{"tool_name":"Write","tool_input":{"file_path":"a.ts","content":"AKIAIOSFODNN7EXAMPLE"}}' guard-secrets.sh 2
t "PEM header"                 '{"tool_name":"Write","tool_input":{"file_path":"a.ts","content":"-----BEGIN RSA PRIVATE KEY-----"}}' guard-secrets.sh 2
t "yaml bare secret"           '{"tool_name":"Write","tool_input":{"file_path":"a.yml","content":"password: Sup3rS3cretValue"}}' guard-secrets.sh 2
t "java quoted secret"         '{"tool_name":"Write","tool_input":{"file_path":"A.java","content":"String secret = \"hunter2hunter2\";"}}' guard-secrets.sh 2
echo "guard-secrets.sh — allows"
t "env-var placeholder"        '{"tool_name":"Write","tool_input":{"file_path":"a.yml","content":"password: ${DB_PASSWORD}"}}' guard-secrets.sh 0
t "spring placeholder+default" '{"tool_name":"Write","tool_input":{"file_path":"a.yml","content":"password: ${DB_PASSWORD:changeme}"}}' guard-secrets.sh 0
t "angle placeholder"          '{"tool_name":"Write","tool_input":{"file_path":"a.yml","content":"api_key: <your-key-here>"}}' guard-secrets.sh 0
t "docs may show a sample"     '{"tool_name":"Write","tool_input":{"file_path":"docs/x.md","content":"export T=ghp_0123456789012345678901234567890123456"}}' guard-secrets.sh 0
t "ordinary code"              '{"tool_name":"Write","tool_input":{"file_path":"A.java","content":"private final JobService jobService;"}}' guard-secrets.sh 0

# The payload field is `agent_type` (Claude Code common input fields), NOT `agent_name`.
# These tests previously used `agent_name` and passed against a guard that read the same
# non-existent field — test and code shared one wrong assumption, so the suite was green
# while the guard allowed every agent through. Hence the explicit unknown-agent case below.
echo "guard-pipeline-owner.sh"
t "lead-developer blocked"     '{"tool_name":"Edit","tool_input":{"file_path":".github/workflows/ci.yml"},"agent_type":"lead-developer"}'            guard-pipeline-owner.sh 2
t "security-auditor blocked"   '{"tool_name":"Edit","tool_input":{"file_path":".github/workflows/cd.yml"},"agent_type":"security-auditor"}'          guard-pipeline-owner.sh 2
t "tester blocked"             '{"tool_name":"Edit","tool_input":{"file_path":".github/workflows/cd.yml"},"agent_type":"tester"}'                    guard-pipeline-owner.sh 2
t "unknown agent blocked"      '{"tool_name":"Edit","tool_input":{"file_path":".github/workflows/ci.yml"},"agent_type":"something-new"}'             guard-pipeline-owner.sh 2
t "engineer allowed"           '{"tool_name":"Edit","tool_input":{"file_path":".github/workflows/ci.yml"},"agent_type":"fullstack-devops-engineer"}' guard-pipeline-owner.sh 0
t "main session allowed"       '{"tool_name":"Edit","tool_input":{"file_path":".github/workflows/ci.yml"}}'                                          guard-pipeline-owner.sh 0
t "stale field is NOT trusted" '{"tool_name":"Edit","tool_input":{"file_path":".github/workflows/ci.yml"},"agent_name":"fullstack-devops-engineer"}' guard-pipeline-owner.sh 0
t "source edits unaffected"    '{"tool_name":"Edit","tool_input":{"file_path":"backend/src/A.java"},"agent_type":"lead-developer"}'                   guard-pipeline-owner.sh 0

echo "guard-stage.sh — the stage machine is a wall, not a suggestion"
t "unknown stage blocked"      '{"tool_input":{"command":"gh api repos/o/r/issues/4/labels -X POST -f labels[]=stage:nonsense"}}' guard-stage.sh 2
t "non-stage label ignored"    '{"tool_input":{"command":"gh api repos/o/r/issues/4/labels -X POST -f labels[]=type:bug"}}'       guard-stage.sh 0
t "label removal ignored"      '{"tool_input":{"command":"gh api repos/o/r/issues/4/labels/stage:ready -X DELETE"}}'              guard-stage.sh 0
t "unrelated command ignored"  '{"tool_input":{"command":"gh issue list"}}'                                                       guard-stage.sh 0

echo "guard-merge.sh — merge only against evidence"
t "merge to main blocked"      '{"tool_input":{"command":"gh api repos/o/r/pulls/9/merge -X PUT -f base=main"}}'                  guard-merge.sh 2
t "merge without a PR number"  '{"tool_input":{"command":"gh pr merge --squash"}}'                                                guard-merge.sh 2
t "unrelated command ignored"  '{"tool_input":{"command":"gh pr list"}}'                                                          guard-merge.sh 0

echo
echo "  passed $pass, failed $fail"
[ "$fail" -eq 0 ] || exit 1
