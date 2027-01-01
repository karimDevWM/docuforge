#!/usr/bin/env bash
# PostToolUse(Write|Edit) -- auto-format what was just written, so formatting never
# reaches review as a finding. Non-blocking: a formatter failure must not stop work.
set -uo pipefail
input=$(cat)
path=$(printf '%s' "$input" | jq -r '.tool_input.file_path // ""')
root=$(printf '%s' "$input" | jq -r '.cwd // "."')

case "$path" in
  *.java)
      [ -x "$root/backend/mvnw" ] || exit 0
      (cd "$root/backend" && timeout 120 ./mvnw -q spotless:apply >/dev/null 2>&1) \
        && echo "spotless: formatted" || true ;;
  *.ts|*.html|*.scss|*.css)
      case "$path" in *frontend/*) ;; *) exit 0 ;; esac
      [ -d "$root/frontend/node_modules" ] || exit 0
      (cd "$root/frontend" && timeout 60 npx prettier --write "$path" >/dev/null 2>&1) \
        && echo "prettier: formatted" || true ;;
esac
exit 0
