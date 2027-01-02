# DocuForge dev container

One container with everything needed to build, test and run DocuForge, and to drive the AI
workflow (`claude`, `/deliver`, the hooks) from inside it.

## What is inside

| Tool | Why |
|---|---|
| Java 21 (Temurin), `./mvnw` → Maven 3.9.11 | backend build, tests, Spotless, Checkstyle |
| Node 22 LTS, npm | Angular frontend, Playwright (Chromium installed once `frontend/` exists) |
| Docker (private daemon, docker-in-docker) | Testcontainers (`./mvnw verify`), `docker compose`, image builds |
| LibreOffice Writer (headless) + Carlito/Caladea/Liberation fonts | DOCX→PDF adapter and its tests |
| Tesseract (+ eng, osd) | OCR fallback via tess4j |
| `gh`, `jq`, `python3`, `shellcheck` | the hooks in `.claude/hooks/` and the `scripts/` |
| Claude Code CLI + VS Code extension | the agents |
| `tmux` | Claude in one pane, the agent watcher in another |

## First start

1. Open the repository folder in VS Code and pick **Dev Containers: Reopen in Container**.
   Open the main checkout, **not a `git worktree`**: a worktree's `.git` is a pointer to an
   absolute host path that does not exist inside the container, so git fails there.
2. Wait for `post-create.sh`. It prints the toolchain versions and what is left to do.
3. Log in once. All three logins live in named volumes and survive **Rebuild Container**:

   ```bash
   claude            # log in when prompted; stored in the docuforge-claude-config volume
   gh auth login     # the hooks call the GitHub API; stored in docuforge-gh-config
   ```

## Pushing to GitHub

The remote is SSH (`git@github.com:…`). VS Code forwards your **host's SSH agent** into the
container, so no private key is ever copied in. Check from a container terminal:

```bash
ssh-add -l                 # must list your key
ssh -T git@github.com      # "Hi <you>! You've successfully authenticated…"
git push -u origin <your-branch>
```

If `ssh-add -l` says *The agent has no identities*, load the key **on the Mac** and reload the
window:

```bash
ssh-add --apple-use-keychain ~/.ssh/id_ed25519
```

No SSH? Push over HTTPS with the gh login instead: `gh auth setup-git`, then
`git remote set-url origin https://github.com/<owner>/docuforge.git`.

VS Code copies your host `~/.gitconfig`, so commits carry your usual name and email. The
repository's guardrails apply unchanged: the hooks still refuse a push to `main`, a force-push,
and the other actions listed in `.claude/settings.json`.

## Watching the agents work

Three views, from the most live to the most summarised:

- **The Claude Code panel** (VS Code extension): the conversation, with each subagent's run
  shown as it goes.
- **`./scripts/ai/watch-agents.sh`** in a second terminal: one line per tool call, coloured per
  agent, for the newest session (or pass a session id). It reads the transcripts in
  `$CLAUDE_CONFIG_DIR/projects/` and prints only tool names and short targets, never file
  contents.

  ```
  14:02:11 main                   Agent      -> lead-developer: Plan ticket 12
  + agent started: lead-developer
  14:02:15 lead-developer         Read       /workspaces/docuforge/docs/adr/0005-…md
  14:02:19 lead-developer         Bash       List open PRs for the ticket
  ```

  With tmux: `tmux new -s work`, `claude`, then `Ctrl-b %` and run the watcher in the new pane.
- **`/workflow-report`**: tokens and tool use per agent once runs have finished, from the
  ledger in `.claude/metrics/usage.jsonl` (in the workspace, so it is kept on the host).

## Volumes

| Volume | Mounted at | Holds |
|---|---|---|
| `docuforge-claude-config` | `~/.claude` (`CLAUDE_CONFIG_DIR`) | Claude login, settings, session transcripts |
| `docuforge-gh-config` | `~/.config/gh` | gh login |
| `docuforge-m2` | `~/.m2` | Maven cache |
| *(feature-managed)* | `/var/lib/docker` | images pulled by the inner Docker daemon |

To log out for good or start clean: close the window, then
`docker volume rm docuforge-claude-config docuforge-gh-config`.

## Notes

- The inner Docker daemon is a current Moby. `post-create.sh` writes
  `~/.docker-java.properties` with `api.version=1.44`, the fix in CLAUDE.md §9.
- `gh` and Claude Code logins are credentials: the volumes are local to your Docker engine and
  never part of the image or the repository.
- Give Docker Desktop at least 4 CPUs and 8 GB: LibreOffice, a JVM and Testcontainers' Postgres
  run at the same time during `./mvnw verify`.
