#!/usr/bin/env python3
"""Golden REST evidence runner.

Replays every published scenario through the live interest-engine REST contract,
compares each response against the documented oracle, exercises the backdated
adjustment and its idempotent replay, and proves the capitalization roll-forward.

Usage:
    API_URL=http://localhost:8091 python3 tools/api_golden.py

Output:
    evidence/api_results.json
"""
from __future__ import annotations

import json
import os
import sys
import time
import urllib.error
import urllib.request
from datetime import datetime, timezone
from decimal import Decimal
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
API_URL = os.environ.get("API_URL", "http://localhost:8091").rstrip("/")
RESULT_FILE = ROOT / "evidence" / "api_results.json"

STORED_TOLERANCE = Decimal("0.00001")
RATE_TOLERANCE = Decimal("1e-12")
CASH_TOLERANCE = Decimal("0.005")


def call(method: str, path: str, body: dict | None = None) -> dict | list:
    data = None if body is None else json.dumps(body).encode("utf-8")
    request = urllib.request.Request(
        f"{API_URL}{path}",
        data=data,
        method=method,
        headers={"Content-Type": "application/json", "Accept": "application/json"},
    )
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            payload = response.read().decode("utf-8")
            return json.loads(payload) if payload else {}
    except urllib.error.HTTPError as error:
        detail = error.read().decode("utf-8", errors="replace")
        raise RuntimeError(f"{method} {path} -> HTTP {error.code}: {detail}") from error


def dec(value) -> Decimal | None:
    if value is None:
        return None
    return Decimal(str(value))


def check(name: str, expected, actual, ok: bool) -> dict:
    return {"name": name, "expected": expected, "actual": actual, "ok": bool(ok)}


def within(actual: Decimal | None, expected: Decimal, tolerance: Decimal) -> bool:
    return actual is not None and abs(actual - expected) <= tolerance


def evaluate_calculation(result: dict, expected: dict) -> list[dict]:
    checks: list[dict] = []

    if expected.get("stored") is not None:
        want = dec(expected["stored"])
        got = dec(result.get("dailyAccrualStored"))
        checks.append(check("stored accrual (5 dp)", str(want), str(got),
                            within(got, want, STORED_TOLERANCE)))

    if expected.get("display") is not None:
        want = dec(expected["display"])
        got = dec(result.get("displayAmount"))
        checks.append(check("display amount (2 dp)", str(want), str(got),
                            within(got, want, CASH_TOLERANCE)))

    if expected.get("dailyFactor") is not None:
        checks.append(check("daily factor (14 dp)", expected["dailyFactor"],
                            result.get("dailyRateFactor"),
                            result.get("dailyRateFactor") == expected["dailyFactor"]))

    if expected.get("appliedRate") is not None:
        want = dec(expected["appliedRate"])
        got = dec(result.get("appliedRate"))
        checks.append(check("applied rate", str(want), str(got),
                            within(got, want, RATE_TOLERANCE)))

    if expected.get("interestType") is not None:
        checks.append(check("interest type", expected["interestType"],
                            result.get("interestType"),
                            result.get("interestType") == expected["interestType"]))

    if expected.get("nciFee") is not None:
        want = dec(expected["nciFee"])
        got = dec(result.get("nciFee"))
        checks.append(check("NCI fee", str(want), str(got), within(got, want, CASH_TOLERANCE)))

    if expected.get("exceptionCode") is not None:
        checks.append(check("exception code", expected["exceptionCode"],
                            result.get("exceptionCode"),
                            result.get("exceptionCode") == expected["exceptionCode"]))

    rule = expected.get("ruleAssertion")
    if rule and "PRIOR_FIXING_APPLIED" in rule:
        warnings = ", ".join(result.get("warnings") or [])
        checks.append(check("audit warning", "PRIOR_FIXING_APPLIED", warnings or "none",
                            "PRIOR_FIXING_APPLIED" in warnings))

    checks.append(check("reconciliation", "BALANCED", result.get("reconciliationStatus"),
                        result.get("reconciliationStatus") == "BALANCED"))
    return checks


def main() -> int:
    started = datetime.now(timezone.utc)
    registry = call("GET", "/api/v1/scenarios")
    scenarios = registry["scenarios"]

    cases: list[dict] = []
    run_id = started.strftime("%H%M%S")
    adjustment_key = f"API-{run_id}-TC-022"
    adjustment_body = {
        "accountId": "ACC-022",
        "valueDate": "2026-03-01",
        "postingDate": "2026-03-04",
        "deltaBalance": 50000.00,
        "reasonCode": "BACKDATED_DEPOSIT",
        "schemeCode": "SCH-HKD-C-05",
        "idempotencyKey": adjustment_key,
    }
    adjustment_posted = False

    for scenario in scenarios:
        for case in scenario["cases"]:
            kind = case["kind"]
            label = case["label"]
            entry: dict = {"id": scenario["id"], "label": label, "kind": kind,
                           "requirement": scenario["requirement"], "checks": []}

            try:
                if kind == "CALCULATION":
                    body = dict(case["request"])
                    if case.get("schedule"):
                        body["schedule"] = case["schedule"]
                    result = call("POST", "/api/v1/interest/calculate", body)
                    entry["checks"] = evaluate_calculation(result, case.get("expected") or {})
                    entry["segments"] = len(result.get("breakdown", {}).get("segments") or [])
                    entry["tierMethod"] = result.get("tierMethod")
                    entry["dayCountMethod"] = result.get("dayCountMethod")

                elif kind == "ADJUSTMENT" and scenario["id"] == "TC-022":
                    before = len(call("GET", "/api/v1/adjustments?accountId=ACC-022"))
                    outcome = call("POST", "/api/v1/adjustments", adjustment_body)
                    adjustment_posted = True
                    after = len(call("GET", "/api/v1/adjustments?accountId=ACC-022"))
                    ops = case["ops"]
                    delta = dec(outcome["adjustment"]["deltaAmount"])
                    entry["checks"] = [
                        check("delta amount", str(ops["expectedDelta"]), str(delta),
                              within(delta, dec(ops["expectedDelta"]), STORED_TOLERANCE)),
                        check("replayed days", ops["replayedDays"], outcome["replayedDays"],
                              outcome["replayedDays"] == ops["replayedDays"]),
                        check("first submission not suppressed", False,
                              outcome["duplicateSuppressed"],
                              outcome["duplicateSuppressed"] is False),
                        check("journal grew by one", before + 1, after, after == before + 1),
                    ]
                    entry["idempotencyKey"] = adjustment_key

                elif kind == "ADJUSTMENT" and scenario["id"] == "TC-023":
                    if not adjustment_posted:
                        call("POST", "/api/v1/adjustments", adjustment_body)
                    before = len(call("GET", "/api/v1/adjustments?accountId=ACC-022"))
                    replay = call("POST", "/api/v1/adjustments", adjustment_body)
                    after = len(call("GET", "/api/v1/adjustments?accountId=ACC-022"))
                    ops = case["ops"]
                    delta = dec(replay["adjustment"]["deltaAmount"])
                    entry["checks"] = [
                        check("replay delta unchanged", str(ops["expectedDelta"]), str(delta),
                              within(delta, dec(ops["expectedDelta"]), STORED_TOLERANCE)),
                        check("duplicate suppressed", True, replay["duplicateSuppressed"],
                              replay["duplicateSuppressed"] is True),
                        check("no new journal row", before, after, after == before),
                        check("message reports suppression", "suppressed or existing",
                              replay.get("message"),
                              any(word in (replay.get("message") or "").lower()
                                  for word in ("duplicate", "existing", "suppress"))),
                    ]

                elif kind == "CAPITALIZATION":
                    outcome = call("POST", "/api/v1/postings/capitalize", {
                        "accountId": "ACC-TC024",
                        "periodStart": "2026-02-01",
                        "periodEnd": "2026-02-28",
                        "postingDate": "2026-02-28",
                    })
                    ops = case["ops"]
                    entry["checks"] = [
                        check("opening position", str(ops["opening"]), str(outcome["openingPosition"]),
                              within(dec(outcome["openingPosition"]), dec(ops["opening"]), STORED_TOLERANCE)),
                        check("accrued in period", str(ops["accruals"]), str(outcome["accruedInPeriod"]),
                              within(dec(outcome["accruedInPeriod"]), dec(ops["accruals"]), STORED_TOLERANCE)),
                        check("adjustments in period", str(ops["adjustments"]), str(outcome["adjustmentsInPeriod"]),
                              within(dec(outcome["adjustmentsInPeriod"]), dec(ops["adjustments"]), STORED_TOLERANCE)),
                        check("capitalised amount", str(ops["capitalized"]), str(outcome["capitalizedAmount"]),
                              within(dec(outcome["capitalizedAmount"]), dec(ops["capitalized"]), STORED_TOLERANCE)),
                        check("closing position", str(ops["expectedClosing"]), str(outcome["closingPosition"]),
                              within(dec(outcome["closingPosition"]), dec(ops["expectedClosing"]), STORED_TOLERANCE)),
                        check("roll-forward status", "BALANCED", outcome["reconciliation"]["status"],
                              outcome["reconciliation"]["status"] == "BALANCED"),
                    ]
                else:
                    entry["skipped"] = True
            except Exception as error:  # noqa: BLE001 - evidence runner keeps going
                entry["checks"] = [check("request executed", "success", str(error), False)]

            entry["pass"] = bool(entry["checks"]) and all(item["ok"] for item in entry["checks"])
            cases.append(entry)
            status = "PASS" if entry["pass"] else "FAIL"
            print(f'{scenario["id"]} {label} {kind} {status}')

    passed = sum(1 for case in cases if case["pass"])
    summary = {
        "scenarios": len(scenarios),
        "cases": len(cases),
        "passed": passed,
        "failed": len(cases) - passed,
    }

    RESULT_FILE.parent.mkdir(parents=True, exist_ok=True)
    RESULT_FILE.write_text(json.dumps({
        "startedAt": started.isoformat(),
        "finishedAt": datetime.now(timezone.utc).isoformat(),
        "apiUrl": API_URL,
        "summary": summary,
        "cases": cases,
    }, indent=2), encoding="utf-8")

    print(f"\n{passed}/{len(cases)} REST cases PASS · evidence -> {RESULT_FILE}")
    return 0 if summary["failed"] == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
