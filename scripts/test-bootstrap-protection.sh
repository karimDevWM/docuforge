#!/usr/bin/env bash
# Smoke-test bootstrap-protection.sh against a stubbed gh, so it never touches GitHub.
#
# Exists because the script silently protected develop and then died before main: its last
# statement was `[ -z "$CHECKS" ] && echo ...`, whose exit status becomes the function's, so with
# CHECKS set it returned 1 and `set -e` stopped everything without printing a word.
#
# Neither `bash -n` nor shellcheck catches that, and the only visible symptom was a half-
# configured repository that looked fine in the terminal. A script that configures security
# settings has to be run, not just linted.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1

STUB=$(mktemp -d)
trap 'rm -rf "$STUB"' EXIT
cat > "$STUB/gh" <<'STUBEOF'
#!/usr/bin/env bash
# Always drain stdin. The real gh reads the --input payload; a stub that exits without reading
# gives jq a SIGPIPE, which under `set -o pipefail` looks exactly like the script failing.
case "$*" in
  *"--input"*) cat >/dev/null 2>&1 || true ;;
esac
case "$*" in
  *"--jq .permissions.admin"*) echo true ;;
  *"check-runs"*) printf 'guardrail hooks\nshell syntax\ndata and backlog\nagent and skill definitions\n' ;;
  *) : ;;
esac
exit 0
STUBEOF
chmod +x "$STUB/gh"

pass=0 fail=0
check() { # description  expected-substring  output
  printf '  %-52s ' "$1"
  if printf '%s' "$3" | grep -qF "$2"; then echo "ok"; pass=$((pass+1))
  else echo "FAIL (missing: $2)"; fail=$((fail+1)); fi
}

echo "with required checks (the path that used to die after develop)"
out=$(PATH="$STUB:$PATH" CHECKS="guardrail hooks;shell syntax;data and backlog;agent and skill definitions" \
      bash scripts/github/bootstrap-protection.sh 2>&1); rc=$?
printf '  %-52s ' "exit status is 0"; [ "$rc" -eq 0 ] && { echo "ok"; pass=$((pass+1)); } || { echo "FAIL (exit $rc)"; fail=$((fail+1)); }
check "protects develop"           "Protecting develop" "$out"
check "REACHES AND PROTECTS MAIN"  "Protecting main"    "$out"
check "verifies checks first"      "ok      guardrail hooks" "$out"
check "binds admins by default"    "admins bound: 1"    "$out"
check "sets the default branch"    "default branch"     "$out"

echo "without required checks (the permissive default path)"
out=$(PATH="$STUB:$PATH" bash scripts/github/bootstrap-protection.sh 2>&1); rc=$?
printf '  %-52s ' "exit status is 0"; [ "$rc" -eq 0 ] && { echo "ok"; pass=$((pass+1)); } || { echo "FAIL (exit $rc)"; fail=$((fail+1)); }
check "still reaches main"         "Protecting main"    "$out"
check "says no checks are required" "no required status checks" "$out"

echo "refuses a check GitHub has never reported"
out=$(PATH="$STUB:$PATH" CHECKS="guardrail hooks;a check that does not exist" \
      bash scripts/github/bootstrap-protection.sh 2>&1); rc=$?
printf '  %-52s ' "exits non-zero"; [ "$rc" -ne 0 ] && { echo "ok"; pass=$((pass+1)); } || { echo "FAIL (exit 0)"; fail=$((fail+1)); }
check "names the missing check"    "MISSING a check that does not exist" "$out"
check "does not protect anything"  "Refusing to continue" "$out"

echo
echo "  passed $pass, failed $fail"
[ "$fail" -eq 0 ] || exit 1
