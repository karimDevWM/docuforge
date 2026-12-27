#!/usr/bin/env python3
"""Aggregate the AI workflow consumption ledger into a readable report.

Reads  .claude/metrics/usage.jsonl   (append-only, written by .claude/hooks/track-usage.sh)
Prices .claude/metrics/pricing.json  (local table — cost figures are ESTIMATES)

Token counts are measured facts taken from the session transcript. Cost is not: there is no
billing API to reconcile against, so every monetary figure here is an estimate and is labelled
as one. Do not present it as an amount charged.

Usage:
  ./usage-report.py                      # last 7 days, markdown
  ./usage-report.py --period 30d
  ./usage-report.py --period all --format csv
  ./usage-report.py --by ticket
"""
from __future__ import annotations

import argparse
import json
import sys
from collections import defaultdict
from datetime import datetime, timedelta, timezone
from pathlib import Path


def repo_root() -> Path:
    here = Path(__file__).resolve()
    for parent in here.parents:
        if (parent / ".claude").is_dir():
            return parent
    return here.parent.parent.parent


ROOT = repo_root()
LEDGER = ROOT / ".claude" / "metrics" / "usage.jsonl"
PRICING = ROOT / ".claude" / "metrics" / "pricing.json"

KINDS = ("input", "output", "cache_write", "cache_read")


def load_pricing() -> dict:
    if not PRICING.is_file():
        sys.exit(f"error: no pricing table at {PRICING}")
    return json.loads(PRICING.read_text())


def normalise_model(model: str) -> str:
    """Map a served model id onto a price-table key.

    Served ids carry suffixes (dates, context-window markers). Match the longest configured
    key that the id starts with, so 'claude-sonnet-5-6-20261101' prices as 'claude-sonnet-5-6'.
    """
    table = load_pricing()["models"]
    if model in table:
        return model
    candidates = [k for k in table if model.startswith(k)]
    if candidates:
        return max(candidates, key=len)
    for family in ("opus", "sonnet", "haiku", "fable"):
        if family in model:
            match = [k for k in table if family in k]
            if match:
                return match[0]
    return ""


def cost_of(model: str, tokens: dict, pricing: dict) -> tuple[float, bool]:
    """Return (estimated USD, priced) — priced is False when the model is unknown."""
    key = normalise_model(model)
    rates = pricing["models"].get(key)
    if not rates:
        return 0.0, False
    return (
        sum(tokens.get(k, 0) / 1_000_000 * rates.get(k, 0.0) for k in KINDS),
        True,
    )


def parse_period(period: str) -> datetime | None:
    if period == "all":
        return None
    unit, mult = period[-1], {"d": 1, "w": 7}
    if unit not in mult or not period[:-1].isdigit():
        sys.exit(f"error: bad --period {period!r}; use e.g. 7d, 4w, or all")
    return datetime.now(timezone.utc) - timedelta(days=int(period[:-1]) * mult[unit])


def load_rows(since: datetime | None) -> list[dict]:
    if not LEDGER.is_file() or LEDGER.stat().st_size == 0:
        return []
    rows, malformed = [], 0
    for line in LEDGER.read_text().splitlines():
        line = line.strip()
        if not line:
            continue
        try:
            row = json.loads(line)
            ts = datetime.fromisoformat(row["ts"].replace("Z", "+00:00"))
        except (json.JSONDecodeError, KeyError, ValueError):
            malformed += 1
            continue
        if since is None or ts >= since:
            row["_ts"] = ts
            rows.append(row)
    if malformed:
        print(f"> note: skipped {malformed} malformed ledger line(s)\n", file=sys.stderr)
    return rows


def blank() -> dict:
    return {"runs": 0, "turns": 0, "cost": 0.0, "unpriced": 0,
            "tools": defaultdict(int), "models": set(),
            **{k: 0 for k in KINDS}}


def accumulate(rows: list[dict], key_fn, pricing: dict) -> dict[str, dict]:
    out: dict[str, dict] = defaultdict(blank)
    for row in rows:
        bucket = out[key_fn(row)]
        tokens = row.get("tokens", {})
        bucket["runs"] += 1
        bucket["turns"] += row.get("turns", 0)
        for k in KINDS:
            bucket[k] += tokens.get(k, 0)
        cost, priced = cost_of(row.get("model", ""), tokens, pricing)
        bucket["cost"] += cost
        if not priced:
            bucket["unpriced"] += 1
        if row.get("model"):
            bucket["models"].add(row["model"])
        for tool, n in (row.get("tools") or {}).items():
            bucket["tools"][tool] += n
    return out


def fmt(n: int) -> str:
    return f"{n:,}"


def billable(b: dict) -> int:
    return b["input"] + b["output"] + b["cache_write"]


def markdown(rows: list[dict], pricing: dict, period: str) -> str:
    L: list[str] = []
    w = L.append
    w("# AI workflow consumption report\n")
    w(f"**Period:** {period}  ")
    w(f"**Generated:** {datetime.now(timezone.utc):%Y-%m-%d %H:%M} UTC  ")
    w(f"**Agent runs:** {len(rows)}\n")
    w(f"> Token counts are measured. **Cost is an estimate** from "
      f"`.claude/metrics/pricing.json` (`as_of` {pricing.get('as_of', 'unknown')}); "
      f"there is no billing API to reconcile against.\n")

    total = accumulate(rows, lambda _: "total", pricing)["total"]
    w("## Totals\n")
    w("| Metric | Value |")
    w("|---|---|")
    for k, label in (("input", "Input tokens"), ("output", "Output tokens"),
                     ("cache_write", "Cache write tokens"), ("cache_read", "Cache read tokens")):
        w(f"| {label} | {fmt(total[k])} |")
    w(f"| **Billable** (in + out + cache write) | **{fmt(billable(total))}** |")
    w(f"| Assistant turns | {fmt(total['turns'])} |")
    w(f"| Estimated cost | **${total['cost']:.2f}** |")
    if total["unpriced"]:
        w(f"| Runs with no price entry | {total['unpriced']} (excluded from cost) |")
    w("")

    by_agent = accumulate(rows, lambda r: r.get("agent") or "unknown", pricing)
    w("## By agent\n")
    w("| Agent | Runs | Turns | Input | Output | Cache R | Billable | Est. cost | Share |")
    w("|---|---:|---:|---:|---:|---:|---:|---:|---:|")
    for name, b in sorted(by_agent.items(), key=lambda kv: -kv[1]["cost"]):
        share = (b["cost"] / total["cost"] * 100) if total["cost"] else 0
        w(f"| `{name}` | {b['runs']} | {b['turns']} | {fmt(b['input'])} | {fmt(b['output'])} "
          f"| {fmt(b['cache_read'])} | {fmt(billable(b))} | ${b['cost']:.2f} | {share:.0f}% |")
    w("")

    w("## By model\n")
    by_model = accumulate(rows, lambda r: r.get("model") or "unknown", pricing)
    w("| Model | Runs | Billable | Est. cost |")
    w("|---|---:|---:|---:|")
    for name, b in sorted(by_model.items(), key=lambda kv: -kv[1]["cost"]):
        flag = "" if normalise_model(name) else "  ⚠ no price entry"
        w(f"| `{name}`{flag} | {b['runs']} | {fmt(billable(b))} | ${b['cost']:.2f} |")
    w("")

    # model-policy drift
    policy = pricing.get("agent_model_policy", {})
    drift = []
    for agent, b in by_agent.items():
        want = policy.get(agent)
        if not want:
            continue
        for seen in b["models"]:
            if want not in seen:
                drift.append((agent, want, seen))
    if drift:
        w("### ⚠ Model policy drift\n")
        w("| Agent | Assigned | Observed |")
        w("|---|---|---|")
        for agent, want, seen in sorted(set(drift)):
            w(f"| `{agent}` | {want} | `{seen}` |")
        w("\nAn agent running off its assigned model is a configuration problem "
          "(`.claude/agents/<agent>.md`), not a usage anomaly.\n")

    ticketed = [r for r in rows if r.get("ticket")]
    if ticketed:
        w("## By ticket\n")
        w("| Ticket | Runs | Agents | Billable | Est. cost |")
        w("|---|---:|---|---:|---:|")
        by_ticket = accumulate(ticketed, lambda r: str(r["ticket"]), pricing)
        for t, b in sorted(by_ticket.items(), key=lambda kv: -kv[1]["cost"]):
            agents = len({r.get("agent") for r in ticketed if str(r.get("ticket")) == t})
            ceiling = pricing.get("per_ticket_token_ceiling", 0)
            pct = f" ({billable(b) / ceiling * 100:.0f}% of ceiling)" if ceiling else ""
            w(f"| #{t} | {b['runs']} | {agents} | {fmt(billable(b))}{pct} | ${b['cost']:.2f} |")
        w("")

    w("## Tool usage per agent\n")
    w("How the tokens were spent, not just how many.\n")
    for name, b in sorted(by_agent.items(), key=lambda kv: -kv[1]["cost"]):
        if not b["tools"]:
            continue
        top = sorted(b["tools"].items(), key=lambda kv: -kv[1])[:8]
        w(f"- **`{name}`** — " + ", ".join(f"{t} ×{n}" for t, n in top))
    w("")

    w("## Observations\n")
    obs = []
    if total["cache_write"] > total["cache_read"] and total["cache_write"] > 50_000:
        obs.append(
            f"Cache **writes** ({fmt(total['cache_write'])}) exceed cache **reads** "
            f"({fmt(total['cache_read'])}) — context is being rebuilt rather than reused. "
            "Usually an agent re-reading large files instead of receiving a focused brief.")
    for name, b in by_agent.items():
        bash = b["tools"].get("Bash", 0)
        if bash > 40 and b["output"] > 20_000:
            obs.append(
                f"`{name}` made {bash} Bash calls for {fmt(b['output'])} output tokens — "
                "check for a retry loop around a failing command.")
    for name, b in by_agent.items():
        if policy.get(name) == "haiku" and b["cost"] > total["cost"] * 0.20 and total["cost"]:
            obs.append(
                f"`{name}` is on Haiku yet accounts for {b['cost'] / total['cost'] * 100:.0f}% "
                "of estimated spend — it is probably doing work that belongs to another agent.")
    if not obs:
        obs.append("Nothing anomalous. Spend distribution matches the model policy.")
    for o in obs[:3]:
        w(f"- {o}")
    w("")
    return "\n".join(L)


def csv_out(rows: list[dict], pricing: dict) -> str:
    import csv, io
    buf = io.StringIO()
    wr = csv.writer(buf)
    wr.writerow(["ts", "session_id", "agent", "model", "ticket", "turns",
                 *KINDS, "billable", "estimated_usd", "tools"])
    for r in rows:
        t = r.get("tokens", {})
        cost, _ = cost_of(r.get("model", ""), t, pricing)
        wr.writerow([
            r.get("ts"), r.get("session_id"), r.get("agent"), r.get("model"),
            r.get("ticket") or "", r.get("turns", 0),
            *[t.get(k, 0) for k in KINDS],
            t.get("input", 0) + t.get("output", 0) + t.get("cache_write", 0),
            f"{cost:.6f}",
            ";".join(f"{k}={v}" for k, v in (r.get("tools") or {}).items()),
        ])
    return buf.getvalue()


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__,
                                 formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--period", default="7d", help="7d | 30d | 4w | all (default 7d)")
    ap.add_argument("--format", default="markdown", choices=["markdown", "csv", "json"])
    ap.add_argument("--by", default="agent", choices=["agent", "model", "ticket"],
                    help="primary grouping for --format json")
    args = ap.parse_args()

    pricing = load_pricing()
    rows = load_rows(parse_period(args.period))

    if not rows:
        print(f"# AI workflow consumption report\n\n"
              f"**Period:** {args.period}\n\n"
              f"No ledger rows for this period.\n\n"
              f"The ledger is `{LEDGER.relative_to(ROOT)}`, written by the `SubagentStop` and "
              f"`Stop` hooks in `.claude/settings.json`. If it is empty, either no agent has run "
              f"yet in this repository, or the hooks are not firing — check with `claude --debug`. "
              f"No figures are shown rather than invented.")
        return 0

    if args.format == "markdown":
        print(markdown(rows, pricing, args.period))
    elif args.format == "csv":
        print(csv_out(rows, pricing), end="")
    else:
        key = {"agent": lambda r: r.get("agent"), "model": lambda r: r.get("model"),
               "ticket": lambda r: str(r.get("ticket"))}[args.by]
        agg = accumulate(rows, key, pricing)
        print(json.dumps(
            {k: {**{m: v for m, v in b.items() if m not in ("tools", "models")},
                 "tools": dict(b["tools"]), "models": sorted(b["models"])}
             for k, b in agg.items()},
            indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
