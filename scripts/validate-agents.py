#!/usr/bin/env python3
"""Validate .claude/agents/*.md against the Claude Code subagent spec.

Exists because a malformed agent fails at the moment you try to delegate to it, which is the
worst time to find out. In particular, the docs are explicit that "if no entry in the [tools]
list resolves to a tool, the subagent usually fails to launch" — a typo like `Bash,Reed` is
invisible until a pipeline stalls mid-ticket.

Checks: required fields, name constraints, model alias validity, tool resolvability, and that
every agent named in the model policy exists and vice versa.
"""
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
AGENTS = ROOT / ".claude/agents"
PRICING = ROOT / ".claude/metrics/pricing.json"

VALID_TOOLS = {
    "Read", "Grep", "Glob", "Bash", "Write", "Edit", "Agent", "Task", "Skill",
    "WebFetch", "WebSearch", "NotebookEdit", "TodoWrite", "BashOutput", "KillShell",
}
VALID_MODELS = {"sonnet", "opus", "haiku", "fable", "inherit"}


def field(frontmatter: str, key: str) -> str | None:
    m = re.search(rf"^{key}:\s*(.+)$", frontmatter, re.M)
    return m.group(1).strip() if m else None


def main() -> int:
    problems: list[str] = []
    names: set[str] = set()

    files = sorted(AGENTS.glob("*.md"))
    if not files:
        print(f"error: no agent definitions in {AGENTS}", file=sys.stderr)
        return 1

    for f in files:
        text = f.read_text()
        if not text.startswith("---"):
            problems.append(f"{f.name}: no YAML frontmatter")
            continue
        fm = text.split("---", 2)[1]

        name = field(fm, "name")
        if not name:
            problems.append(f"{f.name}: missing required field 'name'")
        else:
            names.add(name)
            if ":" in name:
                problems.append(f"{f.name}: name '{name}' contains ':', reserved for plugin scoping")
            if len(name) > 256:
                problems.append(f"{f.name}: name exceeds 256 characters")
            if name != f.stem:
                # Permitted by the spec, but a mismatch makes hooks and briefs confusing, since
                # hooks see `name` while humans grep for the filename.
                problems.append(f"{f.name}: name '{name}' does not match the filename")

        if not field(fm, "description"):
            problems.append(f"{f.name}: missing required field 'description'")

        model = field(fm, "model")
        if model and model not in VALID_MODELS and not model.startswith("claude-"):
            problems.append(f"{f.name}: model '{model}' is not a valid alias or model id")

        tools = field(fm, "tools")
        if tools:
            unresolved = [t.strip() for t in tools.split(",") if t.strip() not in VALID_TOOLS]
            if unresolved:
                problems.append(
                    f"{f.name}: tool(s) {unresolved} do not resolve — the subagent will fail to launch")

    if PRICING.is_file():
        policy = set(json.loads(PRICING.read_text()).get("agent_model_policy", {}))
        if policy - names:
            problems.append(f"model policy names agents that do not exist: {sorted(policy - names)}")
        if names - policy:
            problems.append(f"agents missing from the model policy: {sorted(names - policy)}")

    if problems:
        print("Agent definition problems:", file=sys.stderr)
        for p in problems:
            print(f"  {p}", file=sys.stderr)
        return 1

    print(f"{len(files)} agent definitions valid; all covered by the model policy")
    return 0


if __name__ == "__main__":
    sys.exit(main())
