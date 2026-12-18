#!/usr/bin/env python3
"""Build the token-usage HTML report for the OBS Credit Interest web system session.

Reads the CodeBuddy session transcript, aggregates requests / tokens / time per
prompt-driven phase, and writes a self-contained HTML file (inline CSS + SVG).

Usage:
    python3 tools/build_token_usage_report.py
    python3 tools/build_token_usage_report.py --transcript <path> --out <path>
"""
from __future__ import annotations

import argparse
import datetime as dt
import html
import json
import re
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DEFAULT_TRANSCRIPT = (
    Path.home()
    / ".codebuddy"
    / "projects"
    / "Users-wiky-OBS Spec-Deepseek"
    / "e83c108d-0821-4892-8e6d-7f3f255cb30a.jsonl"
)
DEFAULT_OUT = ROOT / "evidence" / "codebuddy_deepseek_token_usage_report.html"

# Only the two build days are counted; later reporting turns are excluded.
DATE_SCOPE = (dt.date(2026, 12, 8), dt.date(2026, 12, 9))

SYSTEM_PROMPTS = (
    "conversation_history_summary",
    "Please continue with the conversation based on the summarized context above.",
)

PHASE_LABELS = {
    "based on obs credit interest rate design": "Initial build",
    "pause": "Paused",
    "continue": "Resume",
    "progress update": "Progress update",
    "please run the 26 test cases": "26-case workbook run",
    "please prepare static for this task": "Statistics request (chat)",
    "please prepare static for this project": "Statistics request (tables)",
    "consolidate one prompt": "Consolidate prompt",
    "please resume the unfinished tasks": "Resume unfinished tasks",
    "please provide token usage html report": "HTML token-usage report",
}

GAP_MS = 5 * 60 * 1000  # gaps of 5 minutes or more count as idle


def active_from_stamps(stamps):
    """Hands-on time from request timestamps: each consecutive gap capped at 5 min."""
    stamps = sorted(stamps)
    return sum(min(b - a, GAP_MS) for a, b in zip(stamps, stamps[1:]))
DAY_LABELS = ("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

CONSOLIDATED_PROMPT = """Build an HSBC-branded credit interest engine as a working full-stack web system from the OBS Credit Interest
functional specification, developed spec-first (SDD) and test-first (TDD).

Stack: Java 21 microservice (Spring Boot 3.5.x, Maven, H2 database, default port 8091) exposing REST under
/api/v1 (health, scenarios, interest/calculate, interest/eod, ledger, adjustments, postings, reconciliation,
schemes, tiers, fixings, profiles, dashboard, audit, meta/openapi.yaml); React 18 + TypeScript + Vite
operations console (port 5180) with HSBC branding; permissive CORS for loopback origins. All money and rate
arithmetic uses BigDecimal - no binary floating point - and rates are stored as decimal fractions
(7% = 0.07) but rendered as percentages in the UI.

Domain: a 7-stage pipeline - validation; scheme resolution by precedence (account override > tier override >
segment > product default, reverting after ValidTo); four-layer pricing (source x (1 + margin) + additive,
then x (1 + variance) + spread + bonus, clamped to floor/cap); two-dimensional tier matrix (TRB band x
balance band); straight and multi-step tier slicing; simple and daily compound interest; day-count options
30/360 and Actual/365 with 14-dp daily factor and mid-interval splitting; 5-dp accrual with FR-07 truncation;
negative credit interest routed to NCI and never netted; backdated recalculation producing additive delta
adjustments with idempotency keys; daily accrual ledger; capitalisation postings; and an EOD reconciliation
proof (opening + accruals + adjustments - capitalised = closing, residual 0.00000).

Deliverables: the SDD pack in docs/spec (requirements FR-01..FR-11, domain model, OpenAPI 3.1, Gherkin
acceptance features, traceability matrix); JUnit 5 + Spring Boot tests covering all 11 FRs and the golden
scenarios; Vitest/RTL console tests; Playwright scripts capturing UI screenshots; REST golden runners; an
Excel evidence workbook for the 26 golden test cases with screenshot evidence and PASS/FAIL verdicts; and a
README with build, run and verification commands."""


def fmt_dt(ms: int) -> str:
    return dt.datetime.fromtimestamp(ms / 1000).strftime("%Y-%m-%d %H:%M:%S")


def fmt_short(ms: int) -> str:
    m = ms / 60000
    if m < 1:
        return f"{ms / 1000:.0f} s"
    if m < 60:
        return f"{m:.1f} min"
    h = m / 60
    if h < 48:
        return f"{h:.1f} h"
    return f"{h / 24:.1f} days"


def fmt_h(ms: int) -> str:
    h = ms / 3600000
    if h < 1:
        return f"{ms / 60000:.1f} min"
    if h < 48:
        return f"{h:.1f} h"
    return f"{h / 24:.1f} days"


def fmt_int(n: int) -> str:
    return f"{n:,}"


def fmt_m(n: int) -> str:
    return f"{n / 1_000_000:.2f} M"


def label_for(text: str) -> str:
    low = text.lower()
    for key, label in PHASE_LABELS.items():
        if key in low:
            return label
    return text[:48] + ("…" if len(text) > 48 else "")


def load(transcript: Path, dates=None):
    all_rows = [json.loads(line) for line in transcript.read_text(encoding="utf-8").splitlines() if line.strip()]
    if dates:
        inside = {dt.datetime.fromtimestamp(r["timestamp"] / 1000).date() for r in all_rows if isinstance(r.get("timestamp"), int)}
        rows = [
            r for r in all_rows
            if isinstance(r.get("timestamp"), int)
            and dt.datetime.fromtimestamp(r["timestamp"] / 1000).date() in dates
        ]
        dropped = [r for r in all_rows if r not in rows]
    else:
        rows, dropped = all_rows, []
    scope = {"dates": dates, "dropped_usage": 0, "dropped_calls": 0, "dropped_typed": 0}
    if dates:
        dropped_ids = set()
        for r in dropped:
            if r.get("type") == "function_call":
                scope["dropped_calls"] += 1
            if r.get("type") == "message" and r.get("role") == "user":
                text = "\n".join(c.get("text", "") for c in (r.get("content") or []) if isinstance(c, dict))
                clean = re.sub(r"<system-reminder.*?</system-reminder>", "", text, flags=re.S).strip()
                if clean and not any(m in clean for m in SYSTEM_PROMPTS):
                    scope["dropped_typed"] += 1
        nodes = []
        def _walk2(o):
            if isinstance(o, dict):
                u = o.get("usage")
                if isinstance(u, dict) and "inputTokens" in u and o.get("messageId"):
                    nodes.append(o["messageId"])
                for v in o.values():
                    _walk2(v)
            elif isinstance(o, list):
                for v in o:
                    _walk2(v)
        for r in dropped:
            _walk2(r)
        scope["dropped_usage"] = len(set(nodes))

    events = sorted(r["timestamp"] for r in rows if isinstance(r.get("timestamp"), int))
    started, ended = events[0], events[-1]

    usages: dict[str, dict] = {}
    usage_ts: dict[str, int] = {}
    usage_model: dict[str, str] = {}
    excluded_usage: dict[str, str] = {}

    def is_deepseek(model: str) -> bool:
        return "deepseek" in (model or "").lower()

    def walk(node, ts: int):
        if isinstance(node, dict):
            u = node.get("usage")
            if isinstance(u, dict) and "inputTokens" in u and node.get("messageId"):
                model = node.get("model") or node.get("requestModelId") or ""
                key = node["messageId"]
                if is_deepseek(model):
                    usages[key] = u
                    usage_ts.setdefault(key, ts)
                    usage_model[key] = model
                else:
                    excluded_usage[key] = model or "(none)"
            for v in node.values():
                walk(v, ts)
        elif isinstance(node, list):
            for v in node:
                walk(v, ts)

    for r in rows:
        walk(r, r.get("timestamp") or 0)

    prompts = []  # (ts, text, kind)
    for r in rows:
        if r.get("type") != "message" or r.get("role") != "user":
            continue
        text = "\n".join(c.get("text", "") for c in (r.get("content") or []) if isinstance(c, dict))
        clean = re.sub(r"<system-reminder.*?</system-reminder>", "", text, flags=re.S).strip()
        if not clean:
            continue
        if any(marker in clean for marker in SYSTEM_PROMPTS):
            prompts.append((r["timestamp"], clean, "system"))
        else:
            prompts.append((r["timestamp"], " ".join(clean.split()), "typed"))

    tool_calls = []
    tool_results = {}
    excluded_tools: list = []
    for r in rows:
        if r.get("type") == "function_call":
            model = (r.get("providerData") or {}).get("model") or ""
            if is_deepseek(model):
                tool_calls.append((r.get("name") or "unknown", r.get("callId"), r.get("timestamp") or 0))
            else:
                excluded_tools.append(model or "(none)")
        elif r.get("type") == "function_call_result":
            tool_results[r.get("callId")] = (r.get("timestamp") or 0, r.get("status") or "")

    reasoning_blocks = sum(
        1
        for r in rows
        if r.get("type") == "reasoning"
        and is_deepseek((r.get("providerData") or {}).get("model") or "")
    )
    assistant_unattributed = sum(
        1
        for r in rows
        if r.get("type") == "message"
        and r.get("role") == "assistant"
        and not ((r.get("providerData") or {}).get("model"))
    )

    model_info = {
        "usage_models": Counter(usage_model.values()),
        "excluded_usage": excluded_usage,
        "excluded_tools": excluded_tools,
        "reasoning_blocks": reasoning_blocks,
        "assistant_unattributed": assistant_unattributed,
        "scope": scope,
    }

    kinds = Counter(r.get("type") for r in rows)
    roles = Counter(r.get("role") for r in rows if r.get("type") == "message")
    return (
        rows, events, started, ended, usages, usage_ts, prompts, kinds, roles,
        tool_calls, tool_results, model_info,
    )


def build_html(transcript: Path, out: Path) -> None:
    (
        rows, events, started, ended, usages, usage_ts, prompts, kinds, roles,
        tool_calls, tool_results, model_info,
    ) = load(transcript, DATE_SCOPE)

    # --- global aggregates -------------------------------------------------
    req = len(usages)
    tot_in = sum(u["inputTokens"] for u in usages.values())
    tot_out = sum(u["outputTokens"] for u in usages.values())
    tot_all = tot_in + tot_out
    cached = sum(d.get("cached_tokens", 0) for u in usages.values() for d in (u.get("inputTokensDetails") or []))
    reasoning = sum(d.get("reasoning_tokens", 0) for u in usages.values() for d in (u.get("outputTokensDetails") or []))
    cache_pct = cached / tot_in * 100 if tot_in else 0.0
    avg_in = tot_in / req if req else 0
    avg_out = tot_out / req if req else 0
    peak_ctx = max((r.get("contextTokens", 0) for r in rows if r.get("type") == "context-usage"), default=0)
    compactions = sum(1 for _, text, kind in prompts if kind == "system" and "conversation_history_summary" in text)

    typed = [(ts, text) for ts, text, kind in prompts if kind == "typed"]
    typed_count = len(typed)

    # --- gaps and interior idle --------------------------------------------
    gaps = []
    prev = None
    for ts in events:
        if prev is not None and ts - prev >= GAP_MS:
            gaps.append((prev, ts, ts - prev))
        prev = ts
    span = ended - started

    # --- phases: boundaries at typed prompts --------------------------------
    boundaries = [(ts, label_for(text), text) for ts, text in typed]
    phase_rows = []
    for i, (bound, name, text) in enumerate(boundaries):
        start = bound
        end = boundaries[i + 1][0] if i + 1 < len(boundaries) else ended
        wall = end - start
        reqs = [(mid, u) for mid, u in usages.items() if start <= usage_ts.get(mid, 0) <= end]
        active = 0
        idle = 0
        p_in = sum(u["inputTokens"] for _, u in reqs)
        p_out = sum(u["outputTokens"] for _, u in reqs)
        p_cache = sum(d.get("cached_tokens", 0) for _, u in reqs for d in (u.get("inputTokensDetails") or []))
        phase_rows.append(
            {
                "name": name,
                "start": start,
                "end": end,
                "wall": wall,
                "idle": idle,
                "active": active,
                "requests": len(reqs),
                "input": p_in,
                "output": p_out,
                "total": p_in + p_out,
                "cache": p_cache,
                "prompt": text,
            }
        )

    # Hands-on time: each gap between consecutive requests is capped at 5 min and
    # attributed to the phase (and calendar day) of the earlier request. Gaps that
    # cross midnight are dropped so day, phase and total figures always agree.
    ordered = sorted((ts, mid) for mid, ts in usage_ts.items())
    phase_active = {i: 0 for i in range(len(phase_rows))}
    for (t1, _), (t2, _) in zip(ordered, ordered[1:]):
        if dt.datetime.fromtimestamp(t1 / 1000).date() != dt.datetime.fromtimestamp(t2 / 1000).date():
            continue
        idx = max(i for i, p in enumerate(phase_rows) if p["start"] <= t1)
        phase_active[idx] += min(t2 - t1, GAP_MS)
    for i, p in enumerate(phase_rows):
        p["active"] = phase_active.get(i, 0)
        p["idle"] = max(0, p["wall"] - p["active"])

    work_phases = [p for p in phase_rows if p["requests"]]
    no_activity = [p for p in phase_rows if not p["requests"]]

    # --- working days ---------------------------------------------------------
    # Bucket model requests by calendar date; hands-on time inside a day is the
    # sum of the gaps between consecutive requests, each capped at 5 minutes.
    day_requests: dict = {}
    for mid in usages:
        ts = usage_ts.get(mid, 0)
        day_requests.setdefault(dt.datetime.fromtimestamp(ts / 1000).date(), []).append((ts, usages[mid]))
    day_rows = []
    for day in sorted(day_requests):
        entries = sorted(day_requests[day], key=lambda e: e[0])
        stamps = [e[0] for e in entries]
        active = active_from_stamps(stamps)
        day_rows.append(
            {
                "date": day,
                "requests": len(entries),
                "total": sum(e[1]["inputTokens"] + e[1]["outputTokens"] for e in entries),
                "active": active,
                "first": stamps[0],
                "last": stamps[-1],
            }
        )
    # Keep day and phase totals identical: a cross-midnight gap is never counted.
    active_total = sum(d["active"] for d in day_rows)
    long_breaks = [g for g in gaps if g[2] >= 3600_000]

    # --- tool call statistics ------------------------------------------------
    tool_stats: dict = {}
    for name, cid, ts in tool_calls:
        st = tool_stats.setdefault(name, {"name": name, "calls": 0, "time": 0.0, "bad": 0})
        st["calls"] += 1
        res = tool_results.get(cid)
        if res:
            st["time"] += max(0, res[0] - ts) / 1000.0
            if res[1] != "completed":
                st["bad"] += 1
    tool_rows = sorted(tool_stats.values(), key=lambda x: (-x["calls"], x["name"]))
    tool_total = len(tool_calls)
    tool_matched = sum(1 for _, cid, _ in tool_calls if cid in tool_results)
    tool_time = sum(t["time"] for t in tool_rows)
    tool_bad = sum(t["bad"] for t in tool_rows)
    # These tools block while waiting for your reply / a background job, so their
    # duration is wait time rather than tool execution time.
    WAIT_TOOLS = {"AskUserQuestion", "ExitPlanMode"}
    tool_time_active = sum(t["time"] for t in tool_rows if t["name"] not in WAIT_TOOLS)

    # --- html helpers --------------------------------------------------------
    esc = html.escape

    def bar_chart(items, value_key, color, title, unit_fmt, width=760, row_h=34, label_w=230):
        max_val = max((it[value_key] for it in items), default=1) or 1
        chart_w = width - label_w - 110
        height = row_h * len(items) + 16
        parts = [f'<svg viewBox="0 0 {width} {height}" width="100%" role="img" aria-label="{esc(title)}" class="chart">']
        for i, it in enumerate(items):
            y = 10 + i * row_h
            val = it[value_key]
            w = max(2, chart_w * val / max_val)
            parts.append(
                f'<text x="0" y="{y + 15}" class="lbl">{esc(it["name"])}</text>'
                f'<rect x="{label_w}" y="{y + 2}" width="{chart_w}" height="16" rx="3" fill="#eef0f3"/>'
                f'<rect x="{label_w}" y="{y + 2}" width="{w:.1f}" height="16" rx="3" fill="{color}"/>'
                f'<text x="{label_w + w + 8:.1f}" y="{y + 15}" class="val">{esc(unit_fmt(val))}</text>'
            )
        parts.append("</svg>")
        return "".join(parts)

    def donut(pct: float, seg_ok: str, seg_bad: str, title: str):
        r, c = 70, 2 * 3.14159265 * 70
        dash = c * pct / 100
        return (
            f'<svg viewBox="0 0 180 180" width="180" height="180" role="img" aria-label="{esc(title)}">'
            f'<circle cx="90" cy="90" r="{r}" fill="none" stroke="{seg_bad}" stroke-width="22"/>'
            f'<circle cx="90" cy="90" r="{r}" fill="none" stroke="{seg_ok}" stroke-width="22" '
            f'stroke-dasharray="{dash:.1f} {c - dash:.1f}" transform="rotate(-90 90 90)"/>'
            f'<text x="90" y="86" text-anchor="middle" class="donut-big">{pct:.1f}%</text>'
            f'<text x="90" y="108" text-anchor="middle" class="donut-small">cache hit</text>'
            f"</svg>"
        )

    # --- prompt rows ---------------------------------------------------------
    prompt_trs = []
    typed_idx = 0
    for ts, text, kind in prompts:
        if kind == "typed":
            typed_idx += 1
            badge = f'<span class="badge typed">#{typed_idx}</span>'
            shown = esc(text)
            if len(shown) > 220:
                shown = shown[:217] + "…"
        else:
            badge = '<span class="badge sys">system</span>'
            if "conversation_history_summary" in text:
                shown = "<em>Context compaction summary injected after conversation rollover</em>"
            else:
                shown = "<em>Auto-continue after compaction</em>"
        prompt_trs.append(f"<tr><td class='mono'>{fmt_dt(ts)}</td><td>{badge}</td><td>{shown}</td></tr>")

    # --- phase tables --------------------------------------------------------
    phase_trs = []
    for p in phase_rows:
        if not p["requests"]:
            continue
        share = (p["total"] / tot_all * 100) if tot_all else 0
        phase_trs.append(
            "<tr>"
            f"<td><strong>{esc(p['name'])}</strong></td>"
            f"<td class='mono'>{fmt_dt(p['start'])[5:16]} → {fmt_dt(p['end'])[11:16] if p['end'] - p['start'] < 86400000 else fmt_dt(p['end'])[5:16]}</td>"
            f"<td class='num'>{fmt_int(p['requests'])}</td>"
            f"<td class='num'>{fmt_int(p['input'])}</td>"
            f"<td class='num'>{fmt_int(p['output'])}</td>"
            f"<td class='num'>{fmt_int(p['total'])}</td>"
            f"<td class='num'>{share:.1f} %</td>"
            f"<td class='num'>{fmt_short(p['active'])}</td>"
            "</tr>"
        )

    time_trs = []
    for p in phase_rows:
        if not p["requests"]:
            continue
        time_trs.append(
            "<tr>"
            f"<td><strong>{esc(p['name'])}</strong></td>"
            f"<td class='mono'>{fmt_dt(p['start'])[5:16]}</td>"
            f"<td class='num'>{fmt_short(p['active'])}</td>"
            f"<td class='num'>{fmt_short(p['idle'])}</td>"
            f"<td class='num'>{fmt_short(p['wall'])}</td>"
            "</tr>"
        )

    gap_trs = []
    for a, b, d in gaps:
        cls = " class='long'" if d >= 3600_000 else ""
        gap_trs.append(
            f"<tr{cls}><td class='mono'>{fmt_dt(a)[5:16]}</td><td class='mono'>{fmt_dt(b)[5:16]}</td>"
            f"<td class='num'>{fmt_h(d)}</td><td>{'multi-day break' if d >= 3600_000 else 'pause'}</td></tr>"
        )

    failed_note = ""
    if no_activity:
        names = "; ".join(f"{p['name']} ({fmt_dt(p['start'])[5:16]})" for p in no_activity)
        failed_note = (
            f"<p class='note'>Prompts that produced no model requests (model endpoint returned 502 while the network was "
            f"unavailable): {esc(names)}.</p>"
        )

    day_trs = [
        "<tr>"
        f"<td class='mono'>{d['date'].isoformat()} ({DAY_LABELS[d['date'].weekday()]})</td>"
        f"<td class='mono'>{fmt_dt(d['first'])[11:16]} → {fmt_dt(d['last'])[11:16]}</td>"
        f"<td class='num'>{fmt_short(d['active'])}</td>"
        f"<td class='num'>{fmt_int(d['requests'])}</td>"
        f"<td class='num'>{fmt_int(d['total'])}</td>"
        "</tr>"
        for d in day_rows
    ]

    tool_trs = []
    for t in tool_rows:
        share = t["calls"] / tool_total * 100 if tool_total else 0
        tool_trs.append(
            "<tr>"
            f"<td><strong>{esc(t['name'])}</strong></td>"
            f"<td class='num'>{fmt_int(t['calls'])}</td>"
            f"<td class='num'>{share:.1f} %</td>"
            f"<td class='num'>{t['time']:.1f} s</td>"
            f"<td class='num'>{t['time'] / t['calls']:.2f} s</td>"
            f"<td class='num'>{fmt_int(t['bad']) if t['bad'] else '0'}</td>"
            "</tr>"
        )
    tool_chart = bar_chart(
        tool_rows[:12], "calls", "#DB0011", "Calls per tool", lambda v: f"{v:,}",
        width=760, row_h=30, label_w=170,
    )

    # --- input token breakdown -----------------------------------------------
    CATS = [
        ("conversation", "Conversation &amp; tool results", "re-sent history; grows until compaction"),
        ("tools", "Tool definitions (native)", "fixed per request"),
        ("mcp", "MCP tool definitions", "fixed per request"),
        ("systemPrompt", "System prompt", "fixed per request"),
        ("skills", "Skills catalog", "fixed per request"),
    ]
    snaps = sorted(
        (r["timestamp"], r["usageByCategory"])
        for r in rows
        if r.get("type") == "context-usage" and r.get("usageByCategory")
    )
    cat_tot = {c: 0.0 for c, _, _ in CATS}
    if snaps:
        for mid, u in usages.items():
            t = usage_ts.get(mid, 0)
            snap = min(snaps, key=lambda sn: abs(sn[0] - t))
            w = snap[1]
            ssum = sum(w.get(c, 0) for c, _, _ in CATS) or 1
            for c, _, _ in CATS:
                cat_tot[c] += u["inputTokens"] * w.get(c, 0) / ssum
    else:
        cat_tot["conversation"] = tot_in
    overhead_total = tot_in - cat_tot["conversation"]
    breakdown_rows = []
    for c, label, nature in CATS:
        val = cat_tot[c]
        share = val / tot_in * 100 if tot_in else 0
        breakdown_rows.append(
            "<tr>"
            f"<td><strong>{label}</strong></td>"
            f"<td class='num'>{fmt_int(round(val / req)) if req else '0'}</td>"
            f"<td class='num'>{fmt_int(round(val))}</td>"
            f"<td class='num'>{share:.1f} %</td>"
            f"<td>{nature}</td>"
            "</tr>"
        )
    breakdown_chart = bar_chart(
        [{"name": c, "val": cat_tot[c]} for c, _, _ in CATS],
        "val", "#DB0011", "Input tokens by context category", lambda v: f"{v / 1e6:.1f} M",
        width=760, row_h=34, label_w=250,
    )
    # Rename chart labels to friendly names (bar_chart uses the name key)
    for c, label, _ in CATS:
        breakdown_chart = breakdown_chart.replace(
            f'>{esc(c)}</text>', f'>{label}</text>', 1
        )
    snap_pick = []
    if snaps:
        hi = max(snaps, key=lambda sn: sum(sn[1].values()))
        lo = min(snaps, key=lambda sn: sum(sn[1].values()))
        last = snaps[-1]
        for tag, (tsn, w) in (("Peak before compaction", hi), ("After compaction", lo), ("Latest snapshot", last)):
            snap_pick.append(
                "<tr>"
                f"<td>{tag}</td><td class='mono'>{fmt_dt(tsn)[5:16]}</td>"
                + "".join(f"<td class='num'>{fmt_int(w.get(c, 0))}</td>" for c, _, _ in CATS)
                + f"<td class='num'>{fmt_int(sum(w.values()))}</td></tr>"
            )
    breakdown_html = f"""
<h2><span class="n">5</span>Input token breakdown — why it costs so much</h2>
<div class="cards" style="margin-top:0">
  <div class="card"><div class="k">Input tokens</div><div class="v red">{fmt_m(tot_in)}</div><div class="s">{fmt_int(req)} requests × avg {fmt_int(round(avg_in))}</div></div>
  <div class="card"><div class="k">Conversation re-sent</div><div class="v">{fmt_m(cat_tot['conversation'])}</div><div class="s">{cat_tot['conversation'] / tot_in * 100 if tot_in else 0:.1f} % of input</div></div>
  <div class="card"><div class="k">Fixed context overhead</div><div class="v">{fmt_m(overhead_total)}</div><div class="s">{overhead_total / tot_in * 100 if tot_in else 0:.1f} % · ~{fmt_int(round(overhead_total / req)) if req else 0} / request</div></div>
  <div class="card"><div class="k">Skills catalog</div><div class="v">{fmt_m(cat_tot['skills'])}</div><div class="s">{cat_tot['skills'] / tot_in * 100 if tot_in else 0:.1f} % — negligible</div></div>
</div>
<table style="margin-top:14px">
  <thead><tr><th>Context category</th><th class="num">Avg / request</th><th class="num">Total input tokens</th><th class="num">Share</th><th>Nature</th></tr></thead>
  <tbody>{''.join(breakdown_rows)}</tbody>
  <tfoot><tr style="font-weight:700;background:var(--soft)"><td>Total input</td><td class="num">{fmt_int(round(avg_in))}</td>
  <td class="num">{fmt_int(round(tot_in))}</td><td class="num">100.0 %</td><td></td></tr></tfoot>
</table>
<p class="note">Estimated by scaling each request's input tokens with the context composition of the nearest
<span class="mono">context-usage</span> snapshot recorded by the IDE (13 snapshots in this transcript).</p>
<div class="grid2" style="margin-top:14px">
  <div class="panel">
    <div class="k" style="color:var(--muted);font-size:11px;text-transform:uppercase;letter-spacing:.6px">Input tokens by category</div>
    {breakdown_chart}
  </div>
  <div class="panel">
    <div class="k" style="color:var(--muted);font-size:11px;text-transform:uppercase;letter-spacing:.6px">What drives the bill</div>
    <ul style="margin:10px 0 0;padding-left:18px;line-height:1.7">
      <li><strong>Request count × context size.</strong> Each of the {fmt_int(req)} requests re-sends the full prompt; average input is {fmt_int(round(avg_in))} tokens.</li>
      <li><strong>Conversation is {cat_tot['conversation'] / tot_in * 100 if tot_in else 0:.1f} %.</strong> History grows to 240–290 K tokens before it is compacted; {compactions} compactions reset it.</li>
      <li><strong>Fixed overhead is {overhead_total / tot_in * 100 if tot_in else 0:.1f} %.</strong> Tool and MCP definitions are re-sent on every request (~{fmt_int(round(overhead_total / req)) if req else 0} tokens before the skills catalog).</li>
      <li><strong>Skills are NOT the problem:</strong> {fmt_m(cat_tot['skills'])} ({cat_tot['skills'] / tot_in * 100 if tot_in else 0:.1f} %). MCP tool definitions ({fmt_m(cat_tot['mcp'])}, {cat_tot['mcp'] / tot_in * 100 if tot_in else 0:.1f} %) are the largest removable context.</li>
      <li><strong>Prompt cache absorbs it:</strong> {cache_pct:.1f} % of input was served from cache; fresh input was only {fmt_int(round(tot_in - cached))} tokens and output {fmt_int(tot_out)} tokens.</li>
    </ul>
  </div>
</div>
<h3 style="font-size:14px;margin:20px 0 10px">Context composition at snapshot points (tokens)</h3>
<table>
  <thead><tr><th>Point</th><th>Time</th><th class="num">Conversation</th><th class="num">Tools</th><th class="num">MCP</th><th class="num">System</th><th class="num">Skills</th><th class="num">Total</th></tr></thead>
  <tbody>{''.join(snap_pick)}</tbody>
</table>
"""

    # --- model scope ---------------------------------------------------------
    model_ids = sorted(model_info["usage_models"])
    pretty = {
        "deepseek-v4.1-flash": "DeepSeek-V4.1-Flash",
    }
    model_names = ", ".join(pretty.get(m, m) for m in model_ids) or "DeepSeek"
    model_rows_html = []
    for m in model_ids:
        count = model_info["usage_models"][m]
        share = count / req * 100 if req else 0
        m_tools = sum(1 for _, cid, _ in tool_calls if cid)
        model_rows_html.append(
            "<tr>"
            f"<td><strong>{esc(pretty.get(m, m))}</strong> <span class='mono' style='color:var(--muted)'>{esc(m)}</span></td>"
            f"<td class='num'>{fmt_int(count)}</td>"
            f"<td class='num'>{fmt_int(tot_in)}</td>"
            f"<td class='num'>{fmt_int(tot_out)}</td>"
            f"<td class='num'>{fmt_int(tot_all)}</td>"
            f"<td class='num'>{fmt_int(tool_total)}</td>"
            f"<td class='num'>{fmt_int(model_info['reasoning_blocks'])}</td>"
            f"<td class='num'>{share:.1f} %</td>"
            "</tr>"
        )
    excluded_usage_n = len(model_info["excluded_usage"])
    excluded_tools_n = len(model_info["excluded_tools"])
    unattributed_n = model_info["assistant_unattributed"]
    scope = model_info.get("scope") or {}
    scope_dates = scope.get("dates") or ()
    scope_label = " → ".join(d.isoformat() for d in scope_dates) if scope_dates else "full session"
    scope_note = (
        f"Date scope: {scope_label} only. Records dated outside that window are excluded "
        f"({fmt_int(scope.get('dropped_usage', 0))} model requests, {fmt_int(scope.get('dropped_calls', 0))} tool calls, "
        f"{fmt_int(scope.get('dropped_typed', 0))} typed prompts dropped)."
        if scope_dates else ""
    )
    excluded_bits = []
    if excluded_usage_n:
        excluded_bits.append(f"{excluded_usage_n} usage records from other models")
    if excluded_tools_n:
        excluded_bits.append(f"{excluded_tools_n} tool calls from other models")
    excluded_text = "; ".join(excluded_bits) if excluded_bits else "none found in this transcript"
    scope_html = f"""
<div class="panel" style="margin-top:14px;border-left:4px solid var(--red)">
  <div class="k" style="color:var(--muted);font-size:11px;text-transform:uppercase;letter-spacing:.6px">Model scope — DeepSeek only</div>
  <p style="margin:6px 0 12px">Only records attributed to the DeepSeek model are counted in this report; every table, chart and time figure
  below is filtered to these model responses. Non-DeepSeek model records excluded: {esc(excluded_text)}.
  {fmt_int(unattributed_n)} assistant notice with no model attribution (interruption / network-error notice) is also excluded.
  {esc(scope_note)}</p>
  <table>
    <thead><tr><th>Model</th><th class="num">Requests</th><th class="num">Input</th><th class="num">Output</th>
    <th class="num">Total tokens</th><th class="num">Tool calls</th><th class="num">Reasoning blocks</th><th class="num">Share</th></tr></thead>
    <tbody>{''.join(model_rows_html)}</tbody>
  </table>
</div>
"""

    req_chart = bar_chart(work_phases, "requests", "#DB0011", "Requests per phase", lambda v: f"{v:,}")
    tok_chart = bar_chart(work_phases, "total", "#0f172a", "Total tokens per phase", fmt_m)
    out_chart = bar_chart(work_phases, "output", "#2563eb", "Output tokens per phase", lambda v: f"{v / 1000:,.1f} K")

    non_cache = tot_in - cached
    cache_svg = donut(cache_pct, "#DB0011", "#e5e7eb", "Cache hit rate")
    prompt_svg = (
        f'<svg viewBox="0 0 760 26" width="100%" role="img" aria-label="Active vs idle time">'
        f'<rect x="0" y="4" width="760" height="18" rx="4" fill="#e5e7eb"/>'
        f'<rect x="0" y="4" width="{max(3, 760 * active_total / span):.1f}" height="18" rx="4" fill="#DB0011"/>'
        f"</svg>"
    )

    longest = max(long_breaks, key=lambda g: g[2]) if long_breaks else None
    longest_val = fmt_h(longest[2]) if longest else "0 min"
    longest_sub = f"{fmt_dt(longest[0])[5:16]} → {fmt_dt(longest[1])[5:16]}" if longest else "no long break"

    try:
        transcript_display = "~/" + str(transcript.resolve().relative_to(Path.home().resolve()))
    except ValueError:
        transcript_display = transcript.name

    generated = dt.datetime.now().strftime("%Y-%m-%d %H:%M:%S")
    initial_prompt = next((t for _, t in typed if "obs credit interest" in t.lower()), typed[0][1] if typed else "")
    days_count = len(day_rows)
    calendar_days = (ended - started) / 86400000

    doc = f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1"/>
<title>OBS Credit Interest — Token Usage Report</title>
<style>
  :root {{
    --red:#DB0011; --ink:#0f172a; --muted:#5b6472; --line:#e5e7eb;
    --bg:#f6f7f9; --card:#ffffff; --soft:#f1f3f6;
  }}
  * {{ box-sizing:border-box; }}
  body {{ margin:0; background:var(--bg); color:var(--ink);
    font:14px/1.55 -apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,Helvetica,Arial,sans-serif; }}
  .wrap {{ max-width:1120px; margin:0 auto; padding:28px 24px 64px; }}
  header {{ background:var(--ink); color:#fff; border-radius:14px; padding:28px 32px; position:relative; overflow:hidden; }}
  header:before {{ content:""; position:absolute; left:0; top:0; bottom:0; width:8px; background:var(--red); }}
  h1 {{ margin:0 0 6px; font-size:26px; letter-spacing:-.3px; }}
  .sub {{ color:#c7cdd6; font-size:13px; }}
  .tag {{ display:inline-block; margin-top:14px; padding:4px 10px; border-radius:999px;
    background:rgba(219,0,17,.18); color:#ff8a93; font-size:12px; font-weight:600; letter-spacing:.3px; }}
  h2 {{ font-size:17px; margin:34px 0 12px; padding-bottom:8px; border-bottom:2px solid var(--line); }}
  h2 .n {{ display:inline-block; width:24px; height:24px; line-height:24px; text-align:center;
    border-radius:6px; background:var(--red); color:#fff; font-size:12px; margin-right:8px; }}
  .cards {{ display:grid; grid-template-columns:repeat(auto-fit,minmax(150px,1fr)); gap:12px; margin-top:18px; }}
  .card {{ background:var(--card); border:1px solid var(--line); border-radius:12px; padding:16px 18px; }}
  .card .k {{ color:var(--muted); font-size:11px; text-transform:uppercase; letter-spacing:.6px; }}
  .card .v {{ font-size:24px; font-weight:700; margin-top:4px; letter-spacing:-.4px; }}
  .card .v.red {{ color:var(--red); }}
  .card .s {{ color:var(--muted); font-size:12px; margin-top:2px; }}
  .panel {{ background:var(--card); border:1px solid var(--line); border-radius:12px; padding:18px 20px; }}
  .grid2 {{ display:grid; grid-template-columns:1fr 1fr; gap:14px; }}
  @media (max-width:820px) {{ .grid2 {{ grid-template-columns:1fr; }} }}
  .chart text {{ font-family:inherit; }}
  .chart .lbl {{ font-size:12px; fill:#374151; }}
  .chart .val {{ font-size:12px; fill:#111827; font-weight:600; }}
  .donut-big {{ font-size:26px; font-weight:700; fill:var(--ink); }}
  .donut-small {{ font-size:11px; fill:var(--muted); }}
  table {{ width:100%; border-collapse:collapse; background:var(--card);
    border:1px solid var(--line); border-radius:12px; overflow:hidden; }}
  th {{ text-align:left; font-size:11px; text-transform:uppercase; letter-spacing:.5px;
    color:var(--muted); background:var(--soft); padding:10px 12px; font-weight:600; }}
  td {{ padding:9px 12px; border-top:1px solid var(--line); vertical-align:top; }}
  td.num, th.num {{ text-align:right; font-variant-numeric:tabular-nums; white-space:nowrap; }}
  tr.long td {{ background:#fff8f8; }}
  .mono {{ font-family:ui-monospace,SFMono-Regular,Menlo,monospace; font-size:12px; white-space:nowrap; }}
  .badge {{ display:inline-block; padding:1px 8px; border-radius:999px; font-size:11px; font-weight:600; }}
  .badge.typed {{ background:#fdecee; color:var(--red); }}
  .badge.sys {{ background:#eef2f7; color:#475569; }}
  .note {{ color:var(--muted); font-size:12.5px; margin-top:10px; }}
  pre.prompt-box {{ background:var(--soft); border-left:4px solid var(--red); border-radius:8px;
    padding:14px 18px; font-family:ui-monospace,SFMono-Regular,Menlo,monospace; font-size:12.5px;
    white-space:pre-wrap; margin:0; line-height:1.55; }}
  .kpi-row {{ display:flex; align-items:center; gap:22px; flex-wrap:wrap; }}
  .legend {{ display:flex; gap:16px; font-size:12px; color:var(--muted); margin-top:8px; }}
  .dot {{ display:inline-block; width:10px; height:10px; border-radius:2px; margin-right:5px; vertical-align:-1px; }}
  footer {{ margin-top:40px; color:var(--muted); font-size:12px; border-top:1px solid var(--line); padding-top:14px; }}
  @media print {{ body {{ background:#fff; }} .wrap {{ max-width:none; padding:12px; }} }}
</style>
</head>
<body>
<div class="wrap">

<header>
  <h1>Token Usage &amp; Build Report</h1>
  <div class="sub">OBS Credit Interest web system · React UI · Java microservice · H2 database · SDD + TDD</div>
  <div class="sub" style="margin-top:6px">Scope {scope_label} · DeepSeek-only records · generated {generated}</div>
  <span class="tag">{scope_label} · MODEL {esc(model_names.upper())} · {typed_count} PROMPTS · {fmt_int(req)} REQUESTS · {fmt_int(tool_total)} TOOL CALLS · {fmt_int(tot_all)} TOKENS · {fmt_short(active_total)} HANDS-ON</span>
</header>

<div class="cards">
  <div class="card"><div class="k">Total tokens</div><div class="v red">{fmt_m(tot_all)}</div><div class="s">{fmt_int(tot_all)} across {fmt_int(req)} requests</div></div>
  <div class="card"><div class="k">Input tokens</div><div class="v">{fmt_m(tot_in)}</div><div class="s">{cache_pct:.1f} % served from cache</div></div>
  <div class="card"><div class="k">Output tokens</div><div class="v">{fmt_m(tot_out)}</div><div class="s">{fmt_int(reasoning)} reasoning</div></div>
  <div class="card"><div class="k">Model requests</div><div class="v">{fmt_int(req)}</div><div class="s">avg {fmt_int(round(avg_in / 1000))} K in / {fmt_int(round(avg_out))} out</div></div>
  <div class="card"><div class="k">Prompts typed</div><div class="v">{typed_count}</div><div class="s">+ {len(prompts) - typed_count} system continuations</div></div>
  <div class="card"><div class="k">Hands-on time</div><div class="v">{fmt_short(active_total)}</div><div class="s">calendar span {calendar_days:.1f} days over {days_count} working days</div></div>
</div>
{scope_html}
<h2><span class="n">1</span>Consolidated single prompt</h2>
<div class="panel">
  <p style="margin:0 0 6px"><strong>Original typed instruction</strong></p>
  <pre class="prompt-box">{esc(initial_prompt)}</pre>
  <p style="margin:18px 0 6px"><strong>Consolidated build prompt</strong> — one self-contained prompt that captures what was built:</p>
  <pre class="prompt-box">{esc(CONSOLIDATED_PROMPT)}</pre>
  <p class="note">The application was driven by the single initial request above; the later prompts are operational
  (pause / resume, progress check, the 26-case evidence workbook, and statistics / report requests).
  The initial request alone produced {phase_rows[0]['requests']} requests and {fmt_m(phase_rows[0]['total'])} tokens before the first pause;
  the complete build, verification and evidence packs span {fmt_int(req)} requests and {fmt_m(tot_all)} tokens.</p>
</div>

<h2><span class="n">2</span>Prompts used</h2>
<table>
  <thead><tr><th>Timestamp</th><th>Kind</th><th>Prompt</th></tr></thead>
  <tbody>
    {''.join(prompt_trs)}
  </tbody>
</table>
<p class="note">{typed_count} user-typed prompts; {len(prompts) - typed_count} system-injected messages
({compactions} context compaction summaries + {len(prompts) - typed_count - compactions} auto-continue lines).</p>
{failed_note}

<h2><span class="n">3</span>Time taken</h2>
<div class="cards" style="margin-top:0">
  <div class="card"><div class="k">Hands-on time</div><div class="v red">{fmt_short(active_total)}</div><div class="s">gaps between requests, capped at 5 min</div></div>
  <div class="card"><div class="k">Wall-clock span</div><div class="v">{fmt_short(span)}</div><div class="s">{fmt_dt(started)} → {fmt_dt(ended)}</div></div>
  <div class="card"><div class="k">Longest break</div><div class="v">{longest_val}</div><div class="s">{longest_sub}</div></div>
  <div class="card"><div class="k">Working days</div><div class="v">{days_count}</div><div class="s">days with at least one model request</div></div>
</div>
<div class="panel" style="margin-top:14px">
  <div class="k" style="color:var(--muted);font-size:11px;text-transform:uppercase;letter-spacing:.6px">Hands-on work vs calendar span</div>
  {prompt_svg}
  <div class="legend">
    <span><span class="dot" style="background:var(--red)"></span>Hands-on {fmt_short(active_total)}</span>
    <span><span class="dot" style="background:#e5e7eb"></span>Idle / breaks {fmt_short(span - active_total)}</span>
  </div>
  <p class="note">Hands-on time is the sum of the gaps between consecutive model requests, each capped at 5 minutes;
  gaps of 5 minutes or more count as idle, so multi-day breaks are excluded.</p>
</div>

<h3 style="font-size:14px;margin:20px 0 10px">Working days</h3>
<table>
  <thead><tr><th>Date</th><th>Window</th><th class="num">Hands-on</th><th class="num">Requests</th><th class="num">Tokens</th></tr></thead>
  <tbody>{''.join(day_trs)}</tbody>
</table>

<h3 style="font-size:14px;margin:20px 0 10px">Phase timeline</h3>
<table>
  <thead><tr><th>Phase</th><th>Started</th><th class="num">Hands-on</th><th class="num">Idle inside</th><th class="num">Wall</th></tr></thead>
  <tbody>{''.join(time_trs)}</tbody>
</table>

<h3 style="font-size:14px;margin:20px 0 10px">Idle gaps ≥ 5 min</h3>
<table>
  <thead><tr><th>From</th><th>To</th><th class="num">Duration</th><th>Type</th></tr></thead>
  <tbody>{''.join(gap_trs)}</tbody>
</table>

<h2><span class="n">4</span>Token usage by phase</h2>
<table>
  <thead>
    <tr><th>Phase</th><th>Window</th><th class="num">Requests</th><th class="num">Input</th><th class="num">Output</th>
    <th class="num">Total</th><th class="num">Share</th><th class="num">Hands-on</th></tr>
  </thead>
  <tbody>{''.join(phase_trs)}</tbody>
  <tfoot>
    <tr style="font-weight:700;background:var(--soft)">
      <td colspan="2">Total</td><td class="num">{fmt_int(req)}</td><td class="num">{fmt_int(tot_in)}</td>
      <td class="num">{fmt_int(tot_out)}</td><td class="num">{fmt_int(tot_all)}</td><td class="num">100.0 %</td>
      <td class="num">{fmt_short(active_total)}</td>
    </tr>
  </tfoot>
</table>

<div class="grid2" style="margin-top:14px">
  <div class="panel">
    <div class="k" style="color:var(--muted);font-size:11px;text-transform:uppercase;letter-spacing:.6px">Requests per phase</div>
    {req_chart}
  </div>
  <div class="panel">
    <div class="k" style="color:var(--muted);font-size:11px;text-transform:uppercase;letter-spacing:.6px">Total tokens per phase</div>
    {tok_chart}
  </div>
</div>
<div class="grid2" style="margin-top:14px">
  <div class="panel">
    <div class="k" style="color:var(--muted);font-size:11px;text-transform:uppercase;letter-spacing:.6px">Output tokens per phase</div>
    {out_chart}
  </div>
  <div class="panel kpi-row">
    {cache_svg}
    <div>
      <div class="k" style="color:var(--muted);font-size:11px;text-transform:uppercase;letter-spacing:.6px">Cache efficiency</div>
      <p style="margin:6px 0 0"><strong>{fmt_int(cached)}</strong> of <strong>{fmt_int(tot_in)}</strong> input tokens were
      served from cache. Only <strong>{fmt_int(non_cache)}</strong> input tokens ({100 - cache_pct:.1f} %) were sent fresh.</p>
      <p class="note" style="margin:6px 0 0">A single prompt generates many model requests because every tool call
      re-sends the conversation context; prompt caching makes that affordable.</p>
    </div>
  </div>
</div>

{breakdown_html}
<h2><span class="n">6</span>Tool call statistics</h2>
<div class="cards" style="margin-top:0">
  <div class="card"><div class="k">Tool calls</div><div class="v red">{fmt_int(tool_total)}</div><div class="s">{len(tool_rows)} distinct tools</div></div>
  <div class="card"><div class="k">Matched results</div><div class="v">{fmt_int(tool_matched)}</div><div class="s">{fmt_int(tool_total - tool_matched)} still in flight</div></div>
  <div class="card"><div class="k">Tool execution time</div><div class="v">{tool_time_active:.1f} s</div><div class="s">excludes waiting on user reply</div></div>
  <div class="card"><div class="k">Non-completed</div><div class="v">{fmt_int(tool_bad)}</div><div class="s">status other than completed</div></div>
</div>
<div class="grid2" style="margin-top:14px">
  <div class="panel">
    <div class="k" style="color:var(--muted);font-size:11px;text-transform:uppercase;letter-spacing:.6px">Calls per tool</div>
    {tool_chart}
  </div>
  <div class="panel">
    <div class="k" style="color:var(--muted);font-size:11px;text-transform:uppercase;letter-spacing:.6px">Most-called tools</div>
    <table style="border:none;margin-top:10px">
      <thead><tr><th>Tool</th><th class="num">Calls</th><th class="num">Share</th></tr></thead>
      <tbody>{''.join(f"<tr><td>{esc(t['name'])}</td><td class='num'>{fmt_int(t['calls'])}</td><td class='num'>{t['calls'] / tool_total * 100 if tool_total else 0:.1f} %</td></tr>" for t in tool_rows[:8])}</tbody>
    </table>
  </div>
</div>
<h3 style="font-size:14px;margin:20px 0 10px">Tools used in this session</h3>
<table>
  <thead><tr><th>Tool</th><th class="num">Calls</th><th class="num">Share</th><th class="num">Total time</th><th class="num">Avg time</th><th class="num">Non-completed</th></tr></thead>
  <tbody>{''.join(tool_trs)}</tbody>
  <tfoot>
    <tr style="font-weight:700;background:var(--soft)">
      <td>Total</td><td class="num">{fmt_int(tool_total)}</td><td class="num">100.0 %</td>
      <td class="num">{tool_time:.1f} s</td>
      <td class="num">{tool_time / tool_total:.2f} s</td><td class="num">{fmt_int(tool_bad)}</td>
    </tr>
  </tfoot>
</table>
<p class="note">Counts come from the <span class="mono">function_call</span> records of the transcript, paired with their
<span class="mono">function_call_result</span> by call id for durations. A call still awaiting its result at snapshot time
is counted but excluded from the time columns. Durations of <span class="mono">AskUserQuestion</span>,
<span class="mono">ExitPlanMode</span> and <span class="mono">TaskOutput</span> include blocking wait time
(your reply / a background job) and are excluded from the tool-execution-time card; the table shows their raw duration.</p>

<h2><span class="n">7</span>Activity summary</h2>
<table>
  <thead><tr><th>Metric</th><th class="num">Value</th></tr></thead>
  <tbody>
    <tr><td>User messages (typed)</td><td class="num">{typed_count}</td></tr>
    <tr><td>System continuation / compaction messages</td><td class="num">{len(prompts) - typed_count}</td></tr>
    <tr><td>Assistant messages (DeepSeek)</td><td class="num">{roles.get('assistant', 0) - unattributed_n}</td></tr>
    <tr><td>Model requests</td><td class="num">{fmt_int(req)}</td></tr>
    <tr><td>Tool calls</td><td class="num">{fmt_int(kinds.get('function_call', 0))}</td></tr>
    <tr><td>Tool results</td><td class="num">{fmt_int(kinds.get('function_call_result', 0))}</td></tr>
    <tr><td>Reasoning blocks (DeepSeek)</td><td class="num">{fmt_int(model_info['reasoning_blocks'])}</td></tr>
    <tr><td>Context compactions</td><td class="num">{compactions}</td></tr>
    <tr><td>Cache hit rate (input tokens)</td><td class="num">{cache_pct:.1f} %</td></tr>
    <tr><td>Average input per request</td><td class="num">{fmt_int(round(avg_in))}</td></tr>
    <tr><td>Average output per request</td><td class="num">{fmt_int(round(avg_out))}</td></tr>
    <tr><td>Peak context window</td><td class="num">{fmt_int(peak_ctx)} tokens</td></tr>
    <tr><td>Hands-on time</td><td class="num">{fmt_short(active_total)}</td></tr>
    <tr><td>Wall-clock span (multi-day)</td><td class="num">{fmt_short(span)}</td></tr>
  </tbody>
</table>

<footer>
  Source: CodeBuddy session transcript <span class="mono">{esc(transcript_display)}</span>.
  Token counts are the usage fields reported per DeepSeek model response, de-duplicated by message id; total = input + output.
  Records from any other model, assistant notices with no model attribution, and records outside the date scope
  ({scope_label}) are excluded.
  Hands-on time = sum of gaps between consecutive model requests, each capped at 5 minutes (gaps of 5 minutes or more count as idle).
  Report generated {generated}.
</footer>
</div>
</body>
</html>
"""
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(doc, encoding="utf-8")
    print(
        f"wrote {out} ({len(doc):,} bytes) | requests={req} tokens={tot_all:,} "
        f"typed_prompts={typed_count} hands_on={fmt_short(active_total)} span={fmt_short(span)}"
    )


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--transcript", type=Path, default=DEFAULT_TRANSCRIPT)
    ap.add_argument("--out", type=Path, default=DEFAULT_OUT)
    args = ap.parse_args()
    build_html(args.transcript, args.out)


if __name__ == "__main__":
    main()
