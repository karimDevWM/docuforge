#!/usr/bin/env bash
# Verify the AI usage ledger attributes tokens to the agent that actually spent them.
#
# The bug this exists to prevent: track-usage.sh read `transcript_path` on SubagentStop, which
# the Claude Code hooks reference defines as the MAIN session's transcript. Every subagent was
# therefore charged for the orchestrator's turns, three agents reported byte-identical figures,
# and the cost-per-ticket and model-drift outputs were artifacts rather than measurements.
#
# Each case below supplies BOTH transcripts with deliberately different numbers, so a row that
# reads the wrong file is unmistakable.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1

WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT
LEDGER=".claude/metrics/usage.jsonl"
SAVED="$WORK/ledger.saved"
[ -f "$LEDGER" ] && cp "$LEDGER" "$SAVED"
restore() { rm -f "$LEDGER" .claude/metrics/.offset-*; [ -f "$SAVED" ] && cp "$SAVED" "$LEDGER"; }
trap 'restore; rm -rf "$WORK"' EXIT

# MAIN transcript: huge numbers, opus. A subagent row must never show these.
cat > "$WORK/main.jsonl" <<'J'
{"type":"assistant","message":{"model":"claude-opus-5","usage":{"input_tokens":900000,"output_tokens":900000,"cache_creation_input_tokens":900000,"cache_read_input_tokens":900000},"content":[{"type":"tool_use","name":"Agent"}]}}
J
# SUBAGENT transcript: small, distinctive, sonnet.
cat > "$WORK/agent.jsonl" <<'J'
{"type":"assistant","message":{"model":"claude-sonnet-5-6","usage":{"input_tokens":111,"output_tokens":222,"cache_creation_input_tokens":333,"cache_read_input_tokens":444},"content":[{"type":"tool_use","name":"Edit"}]}}
J
cat > "$WORK/agent2.jsonl" <<'J'
{"type":"assistant","message":{"model":"claude-haiku-5-5","usage":{"input_tokens":7,"output_tokens":8,"cache_creation_input_tokens":9,"cache_read_input_tokens":10},"content":[{"type":"tool_use","name":"Read"}]}}
J
# A third, so the internal-agent case is not reusing a transcript the tracker has already
# consumed -- the high-water mark is per transcript, so a reused file correctly yields no row.
cat > "$WORK/agent3.jsonl" <<'J'
{"type":"assistant","message":{"model":"claude-haiku-5-5","usage":{"input_tokens":5,"output_tokens":6,"cache_creation_input_tokens":0,"cache_read_input_tokens":0},"content":[{"type":"tool_use","name":"Read"}]}}
J

pass=0 fail=0
ck() { printf '  %-54s ' "$1"; if [ "$2" = "$3" ]; then echo "ok"; pass=$((pass+1));
       else echo "FAIL (got '$2', wanted '$3')"; fail=$((fail+1)); fi; }
fire() { printf '%s' "$1" | .claude/hooks/track-usage.sh >/dev/null 2>&1; }
last() { tail -1 "$LEDGER" 2>/dev/null | jq -r "$1" 2>/dev/null; }
rows() { wc -l < "$LEDGER" 2>/dev/null | tr -d ' '; }

rm -f "$LEDGER" .claude/metrics/.offset-*

echo "SubagentStop must read the SUBAGENT transcript, not the main one"
fire "{\"hook_event_name\":\"SubagentStop\",\"session_id\":\"s1\",\"cwd\":\"$PWD\",\"agent_type\":\"lead-developer\",\"agent_id\":\"ag_1\",\"transcript_path\":\"$WORK/main.jsonl\",\"agent_transcript_path\":\"$WORK/agent.jsonl\"}"
ck "agent attributed"            "$(last .agent)"          "lead-developer"
ck "input from the AGENT file"   "$(last .tokens.input)"   "111"
ck "output from the AGENT file"  "$(last .tokens.output)"  "222"
ck "model from the AGENT file"   "$(last .model)"          "claude-sonnet-5-6"
ck "tool from the AGENT file"    "$(last '.tools.Edit')"   "1"
ck "agent_id recorded"           "$(last .agent_id)"       "ag_1"

echo "a missing agent transcript writes NO row rather than a wrong one"
before=$(rows)
fire "{\"hook_event_name\":\"SubagentStop\",\"session_id\":\"s1\",\"cwd\":\"$PWD\",\"agent_type\":\"tester\",\"transcript_path\":\"$WORK/main.jsonl\"}"
ck "row count unchanged"         "$(rows)"                 "$before"

echo "a second agent gets its own figures, not a copy of the first"
fire "{\"hook_event_name\":\"SubagentStop\",\"session_id\":\"s1\",\"cwd\":\"$PWD\",\"agent_type\":\"ticket-writer\",\"agent_id\":\"ag_2\",\"transcript_path\":\"$WORK/main.jsonl\",\"agent_transcript_path\":\"$WORK/agent2.jsonl\"}"
ck "second agent attributed"     "$(last .agent)"          "ticket-writer"
ck "its own input"               "$(last .tokens.input)"   "7"
ck "its own model"               "$(last .model)"          "claude-haiku-5-5"
ck "distinct from the first"     "$(jq -s '[.[].tokens.input]|unique|length' "$LEDGER")" "2"

echo "Stop still reads the main transcript"
fire "{\"hook_event_name\":\"Stop\",\"session_id\":\"s1\",\"cwd\":\"$PWD\",\"transcript_path\":\"$WORK/main.jsonl\"}"
ck "labelled main-session"       "$(last .agent)"          "main-session"
ck "main figures"                "$(last .tokens.input)"   "900000"

echo "an internal agent is labelled, not passed off as main-session"
fire "{\"hook_event_name\":\"SubagentStop\",\"session_id\":\"s1\",\"cwd\":\"$PWD\",\"agent_type\":\"\",\"transcript_path\":\"$WORK/main.jsonl\",\"agent_transcript_path\":\"$WORK/agent3.jsonl\"}"
ck "labelled internal-agent"     "$(last .agent)"          "internal-agent"

echo "re-firing the same transcript adds nothing"
before=$(rows)
fire "{\"hook_event_name\":\"SubagentStop\",\"session_id\":\"s1\",\"cwd\":\"$PWD\",\"agent_type\":\"lead-developer\",\"agent_id\":\"ag_1\",\"transcript_path\":\"$WORK/main.jsonl\",\"agent_transcript_path\":\"$WORK/agent.jsonl\"}"
ck "idempotent"                  "$(rows)"                 "$before"

# Hashers "missing": stubs that fail with no output, as a shell does for an absent command,
# shadow the real ones on PATH. Before the fix an empty hash gave every transcript the single
# mark `.offset-`, so the second transcript below was treated as already billed.
stub() { mkdir -p "$1"; for c in "${@:2}"; do
           printf '#!/bin/sh\nexit 127\n' > "$1/$c"; chmod +x "$1/$c"; done; }
stub "$WORK/no-sha"  sha256sum shasum openssl
stub "$WORK/no-hash" sha256sum shasum openssl cksum
for n in 4 5 6; do
  printf '{"type":"assistant","message":{"model":"claude-haiku-5-5","usage":{"input_tokens":%s,"output_tokens":1},"content":[]}}\n' "$n$n" \
    > "$WORK/agent$n.jsonl"
done
fire_with() { printf '%s' "$2" | PATH="$1:$PATH" .claude/hooks/track-usage.sh >/dev/null 2>&1; }
sub() { printf '{"hook_event_name":"SubagentStop","session_id":"s1","cwd":"%s","agent_type":"tester","agent_transcript_path":"%s"}' "$PWD" "$1"; }

echo "without sha256sum, shasum or openssl, transcripts still get distinct marks"
before=$(rows)
fire_with "$WORK/no-sha" "$(sub "$WORK/agent4.jsonl")"
fire_with "$WORK/no-sha" "$(sub "$WORK/agent5.jsonl")"
ck "both transcripts billed"     "$(( $(rows) - before ))" "2"
ck "second row has its own input" "$(last .tokens.input)"  "55"
ck "no shared empty-key mark"    "$([ -e .claude/metrics/.offset- ] && echo present || echo absent)" "absent"

echo "with no hasher at all, write no row rather than share a mark"
before=$(rows)
fire_with "$WORK/no-hash" "$(sub "$WORK/agent6.jsonl")"
ck "row count unchanged"         "$(rows)"                 "$before"
ck "no shared empty-key mark"    "$([ -e .claude/metrics/.offset- ] && echo present || echo absent)" "absent"

echo
echo "  passed $pass, failed $fail"
[ "$fail" -eq 0 ] || exit 1
