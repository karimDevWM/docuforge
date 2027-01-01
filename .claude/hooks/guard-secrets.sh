#!/usr/bin/env bash
# PreToolUse(Write|Edit|Bash) -- refuses to let a secret-shaped string enter the repository.
set -uo pipefail
input=$(cat)
tool=$(printf '%s' "$input" | jq -r '.tool_name // ""')
path=$(printf '%s' "$input" | jq -r '.tool_input.file_path // ""')
body=$(printf '%s' "$input" | jq -r '[.tool_input.content, .tool_input.new_string, .tool_input.command] | map(select(. != null)) | join("\n")')

deny() {
  printf 'BLOCKED by guard-secrets: %s\n\nConfiguration is supplied through environment variables only (CLAUDE.md section 4).\n' "$1" >&2
  exit 2
}

# never let a dotenv or key material be written or staged
case "$path" in
  *.env|*.env.*|*.pem|*.p12|*.jks|*id_rsa*|*.keystore) deny "writing '$path' -- key material and dotenv files must not exist in this repo." ;;
esac
if [ "$tool" = "Bash" ] && printf '%s' "$body" | grep -Eq 'git +add[^|;&]*\.env'; then
  deny "staging a .env file."
fi

# secret-shaped literals. .env.example and docs are allowed to show placeholders.
case "$path" in
  *.env.example|*.md|*docs/*) exit 0 ;;
esac

patterns='(ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{36}|github_pat_[A-Za-z0-9_]{70,}|sk-ant-[A-Za-z0-9_-]{20,}|AKIA[0-9A-Z]{16}|-----BEGIN [A-Z ]*PRIVATE KEY-----|eyJhbGciOi[A-Za-z0-9_-]{20,}'
if printf '%s' "$body" | grep -Eq "$patterns"; then
  deny "the content contains a credential-shaped literal."
fi

# assignment of a non-placeholder secret value
# Strip ${...} placeholders before scanning. Spring's ${DB_PASSWORD:changeme} form would
# otherwise self-trip on its own default value, and a guard with false positives gets disabled.
# Trade-off accepted: a weak hardcoded DEFAULT inside a placeholder is not caught here -- that is
# a configuration-review concern, not a leaked-credential one.
scrubbed=$(printf '%s' "$body" | sed -E 's/\$\{[^}]*\}//g')

# value may be quoted (java/ts) or bare (yaml/properties); empty values and <placeholders> pass.
if printf '%s' "$scrubbed" | grep -Eiq '(password|passwd|secret|api_?key|access_?token|private_?key)[[:space:]]*[:=][[:space:]]*["'"'"']?[^"'"'"'$<{%[:space:]][^"'"'"'[:space:]]{7,}'; then
  printf 'BLOCKED by guard-secrets: a hardcoded secret value was detected.\n\nUse an environment variable, or a placeholder like ${DB_PASSWORD}.\nIf this is a test fixture, name it so (e.g. TEST_ONLY_password) and retry.\n' >&2
  exit 2
fi
exit 0
