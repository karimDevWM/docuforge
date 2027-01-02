#!/usr/bin/env bash
# Runs once when the dev container is created. Idempotent: safe to re-run by hand with
#   bash .devcontainer/post-create.sh
set -euo pipefail
cd "$(dirname "$0")/.."

step() { printf '\n\033[1m== %s\033[0m\n' "$1"; }

step "volume ownership"
# A volume created before the Dockerfile made its mount point is root-owned. Claude Code and gh
# then fail to save their logins with an unhelpful error, so fix it rather than explain it.
sudo chown -R "$(id -u):$(id -g)" "$HOME/.claude" "$HOME/.config/gh" "$HOME/.m2"

step "docker-java API version"
# CLAUDE.md section 9: on Docker 29+, Testcontainers falls back to API 1.32 and is refused.
# docker-in-docker installs a current Moby, so pin the API in docker-java's own config file.
if ! grep -qs '^api.version=' "$HOME/.docker-java.properties"; then
  printf 'api.version=1.44\n' >> "$HOME/.docker-java.properties"
fi
cat "$HOME/.docker-java.properties"

step "GitHub SSH host key"
# Pinned, not ssh-keyscan: a scan trusts whoever answers. This is GitHub's published ed25519
# key (https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/githubs-ssh-key-fingerprints).
mkdir -p "$HOME/.ssh" && chmod 700 "$HOME/.ssh"
if ! grep -qs '^github.com ssh-ed25519 ' "$HOME/.ssh/known_hosts"; then
  echo 'github.com ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIOMqqnkVzrm0SdG6UOoqKLsabgH5C9okWi0dh2l9GKJl' \
    >> "$HOME/.ssh/known_hosts"
fi
chmod 600 "$HOME/.ssh/known_hosts"

step "backend dependencies"
# Warm the Maven cache (a volume, so this is slow once). Not fatal: a network hiccup here must
# not leave you without a container.
if [[ -x backend/mvnw ]]; then
  (cd backend && ./mvnw -B -q dependency:go-offline) \
    || echo "warning: dependency prefetch failed; ./mvnw will retry on first build"
fi

step "frontend dependencies"
if [[ -f frontend/package.json ]]; then
  (cd frontend && npm ci && npx --yes playwright install --with-deps chromium) \
    || echo "warning: frontend setup failed; run 'npm ci' in frontend/ by hand"
else
  echo "no frontend/ yet (epic E3); skipped"
fi

step "toolchain"
java -version 2>&1 | head -1
node --version
docker --version
gh --version | head -1
soffice --version 2>/dev/null | head -1 || echo "soffice: missing"
tesseract --version 2>&1 | head -1
claude --version 2>/dev/null || echo "claude: missing"

step "what is left for you"
if [[ -s "$HOME/.claude/.credentials.json" ]]; then
  echo "claude: logged in (persisted in the docuforge-claude-config volume)"
else
  echo "claude: run 'claude' once and log in; the login survives rebuilds"
fi
if gh auth status >/dev/null 2>&1; then
  echo "gh:     logged in"
else
  echo "gh:     run 'gh auth login' (the hooks need it); the login survives rebuilds"
fi
# VS Code forwards the host's SSH agent to terminals it opens, which may not include this
# script's shell, so only report what is visible from here.
if ssh-add -l >/dev/null 2>&1; then
  echo "ssh:    agent forwarded from the host; git push over SSH will work"
else
  echo "ssh:    check 'ssh-add -l' in a VS Code terminal. Empty? On the host run"
  echo "        'ssh-add --apple-use-keychain ~/.ssh/id_ed25519' and reload the window"
fi
