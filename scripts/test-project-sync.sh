#!/usr/bin/env bash
# Verify the board sync maps every stage: label to the right project option, offline.
# Runs no network call: --resolve-only reads a fields payload on stdin.
#
# The fixture mirrors GitHub's documented response shape, where an option's `name` is an
# object {html, raw} and its `id` is a STRING, while a field's `id` is an integer. Getting
# either wrong fails silently against a live board, which is why this test exists.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1
F=scripts/fixtures/project-fields.json
S=scripts/github/project-sync.sh
pass=0 fail=0

t() { # label  field  expected "fieldid optionid"
  printf '  %-22s ' "$1"
  got=$(TARGET_STAGE="$1" FIELD_NAME="$2" "$S" --resolve-only < "$F" 2>&1)
  if [ "$got" = "$3" ]; then echo "ok"; pass=$((pass+1))
  else echo "FAIL (got '$got', wanted '$3')"; fail=$((fail+1)); fi
}

echo "stage labels map to board options"
t "stage:proposed"  Stage "67891 opt_prop"
t "stage:triaged"   Stage "67891 opt_trig"
t "stage:ready"     Stage "67891 opt_rdy"
t "stage:in-dev"    Stage "67891 opt_dev"
t "stage:in-review" Stage "67891 opt_rev"
t "stage:merged"    Stage "67891 opt_mrg"
t "stage:in-test"   Stage "67891 opt_tst"
t "stage:verified"  Stage "67891 opt_ver"
t "stage:released"  Stage "67891 opt_rel"

echo "other axes map verbatim"
t "priority:p1-high" Priority "12345 opt_p1"

echo "a bare option name works"
t "In review" Stage "67891 opt_rev"

echo "an unknown option fails loudly rather than silently no-opping"
printf '  %-22s ' "stage:nonsense"
TARGET_STAGE="stage:nonsense" "$S" --resolve-only < "$F" >/dev/null 2>&1
[ $? -eq 1 ] && { echo "ok"; pass=$((pass+1)); } || { echo "FAIL (expected exit 1)"; fail=$((fail+1)); }

echo
echo "  passed $pass, failed $fail"
[ "$fail" -eq 0 ] || exit 1
