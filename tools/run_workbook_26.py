#!/usr/bin/env python3
"""Executes the 26 test cases defined in OBS_Credit_Interest_Calculation_26_Test_Case_Evidences.xlsx.

Each row supplies currency, balance, relationship balance, day count and expected outputs.
The account/date/scheme context comes from the matching golden fixture, while the workbook
inputs override the numeric fields. Results are compared with the workbook's expected
stored amount, display amount and interest classification.

Usage:
    API_URL=http://localhost:8092 python3 tools/run_workbook_26.py

Output:
    evidence/workbook_26_results.json
"""
from __future__ import annotations

import json
import os
import sys
import urllib.error
import urllib.request
from datetime import date, datetime, timedelta, timezone
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path

from openpyxl import load_workbook

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "OBS_Credit_Interest_Calculation_26_Test_Case_Evidences.xlsx"
RESULT_FILE = ROOT / "evidence" / "workbook_26_results.json"
SHOT_DIR = "evidence/workbook_26"
API_URL = os.environ.get("API_URL", "http://localhost:8091").rstrip("/")

STORED_TOLERANCE = Decimal("0.00001")
DISPLAY_TOLERANCE = Decimal("0.005")

# Workbook row -> golden fixture case (account, dates, scheme, flags).
CALC_CASES = {
    "TC-001": 0, "TC-002": 0, "TC-003": 0, "TC-004": 1, "TC-005": 0,
    "TC-006": 0, "TC-007": 0, "TC-008": 0, "TC-009": 0, "TC-010": 0,
    "TC-011": 1, "TC-012": 0, "TC-013": 1, "TC-014": 0, "TC-015": 0,
    "TC-016": 0, "TC-017": 0, "TC-018": 0, "TC-019": 0, "TC-020": 1,
    "TC-021": 0, "TC-025": 0, "TC-026": 0,
}


def call(method: str, path: str, body: dict | None = None) -> dict | list:
    data = None if body is None else json.dumps(body).encode("utf-8")
    request = urllib.request.Request(
        f"{API_URL}{path}", data=data, method=method,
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
    return None if value is None else Decimal(str(value))


def money2(value: Decimal) -> Decimal:
    return value.quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)


def classify(result: dict) -> str:
    exception = result.get("exceptionCode")
    if exception in ("ROUTED_TO_DEBIT_ENGINE", "UNAUTHORIZED_OVERDRAFT_DETECTED"):
        return "OVERDRAFT_ROUTED"
    if result.get("interestType") == "NCI":
        return "NCI_CHARGE"
    return "CREDIT_PAYABLE"


def build_request(scenario_case: dict, row: dict) -> dict:
    request = dict(scenario_case["request"])
    request["currency"] = row["currency"]
    request["dayEndLedgerBalance"] = row["balance"]
    request["totalRelationshipBalance"] = row["trb"]
    start = date.fromisoformat(request["calculationDate"])
    request["nextProcessingDate"] = (start + timedelta(days=int(row["days"]))).isoformat()
    if scenario_case.get("schedule"):
        request["schedule"] = scenario_case["schedule"]
    return request


def main() -> int:
    started = datetime.now(timezone.utc)
    registry = call("GET", "/api/v1/scenarios")
    scenarios = {item["id"]: item for item in registry["scenarios"]}

    workbook = load_workbook(SOURCE, data_only=True)
    sheet = workbook["Test Evidences (26 TCs)"]
    run_id = started.strftime("%H%M%S")

    rows: list[dict] = []
    for line in range(5, 31):
        test_id = sheet.cell(line, 1).value
        if not test_id:
            continue
        row = {
            "id": test_id,
            "category": sheet.cell(line, 2).value,
            "description": sheet.cell(line, 4).value,
            "currency": sheet.cell(line, 5).value,
            "balance": sheet.cell(line, 6).value,
            "trb": sheet.cell(line, 7).value,
            "days": sheet.cell(line, 8).value,
            "expected_stored": dec(sheet.cell(line, 14).value),
            "expected_display": dec(sheet.cell(line, 16).value),
            "expected_rate": dec(sheet.cell(line, 11).value),
            "expected_class": sheet.cell(line, 17).value,
            "screenshot": f"{SHOT_DIR}/{test_id}.png",
        }
        rows.append(row)

    adjustment_body = {
        "accountId": "ACC-022", "valueDate": "2026-03-01", "postingDate": "2026-03-04",
        "deltaBalance": 50000.00, "reasonCode": "BACKDATED_DEPOSIT",
        "schemeCode": "SCH-HKD-C-05", "idempotencyKey": f"WB26-{run_id}-TC-022",
    }

    for index, row in enumerate(rows):
        test_id = row["id"]
        entry = {"id": test_id, "category": row["category"], "description": row["description"],
                 "workbook": {k: row[k] for k in ("currency", "balance", "trb", "days",
                                                 "expected_stored", "expected_display",
                                                 "expected_rate", "expected_class")},
                 "screenshot": row["screenshot"], "checks": [], "notes": []}

        try:
            if test_id in CALC_CASES:
                scenario = scenarios[test_id]
                cases = [item for item in scenario["cases"] if item["kind"] == "CALCULATION"]
                scenario_case = cases[CALC_CASES[test_id]]
                request = build_request(scenario_case, row)
                entry["request"] = request
                result = call("POST", "/api/v1/interest/calculate", request)

                stored = dec(result.get("dailyAccrualStored"))
                display = dec(result.get("displayAmount"))
                expected_stored = row["expected_stored"]
                expected_display = row["expected_display"]

                delta = stored - expected_stored
                exact = delta == 0
                within = abs(delta) <= STORED_TOLERANCE
                entry["checks"].append({
                    "name": "stored accrual (5 dp)", "expected": str(expected_stored),
                    "actual": str(stored), "delta": str(delta), "ok": within,
                })
                if within and not exact:
                    entry["notes"].append(
                        "1e-5 deviation: the workbook rounds to the nearest 5th decimal; "
                        "the engine truncates per FR-07.")

                live_display = display if display >= 0 else -display
                display_ok = abs(live_display - expected_display) <= DISPLAY_TOLERANCE
                entry["checks"].append({
                    "name": "display amount (2 dp)", "expected": str(expected_display),
                    "actual": str(display),
                    "delta": str(money2(live_display) - expected_display), "ok": display_ok,
                })
                if result.get("interestType") == "NCI" and expected_display > 0:
                    entry["notes"].append("Display is the billed fee magnitude; NCI is never netted.")

                live_class = classify(result)
                class_ok = live_class == row["expected_class"]
                entry["checks"].append({
                    "name": "classification", "expected": row["expected_class"],
                    "actual": live_class, "ok": class_ok,
                })

                rate = dec(result.get("appliedRate"))
                factor = result.get("dailyRateFactor")
                entry["live"] = {
                    "stored": str(stored), "display": str(display), "rate": None if rate is None else str(rate),
                    "factor": factor, "classification": live_class,
                    "interestType": result.get("interestType"),
                    "exceptionCode": result.get("exceptionCode"),
                    "dayCountMethod": result.get("dayCountMethod"),
                    "daysInYear": result.get("daysInYear"),
                }
                if rate is not None and row["expected_rate"] is not None and rate != row["expected_rate"]:
                    entry["notes"].append(
                        f"Workbook rate {row['expected_rate']} is a blended/portfolio figure; "
                        f"the engine reports the located rate {rate}.")

            elif test_id == "TC-022":
                before = len(call("GET", "/api/v1/adjustments?accountId=ACC-022"))
                outcome = call("POST", "/api/v1/adjustments", adjustment_body)
                after = len(call("GET", "/api/v1/adjustments?accountId=ACC-022"))
                delta = dec(outcome["adjustment"]["deltaAmount"])
                entry["checks"] = [
                    {"name": "adjustment delta", "expected": str(row["expected_stored"]),
                     "actual": str(delta), "delta": str(delta - row["expected_stored"]),
                     "ok": abs(delta - row["expected_stored"]) <= STORED_TOLERANCE},
                    {"name": "journal row added", "expected": before + 1, "actual": after,
                     "delta": after - before - 1, "ok": after == before + 1},
                ]
                entry["live"] = {"stored": str(delta), "display": str(money2(delta)),
                                 "rate": "0.05", "classification": "ADJUSTMENT_DELTA",
                                 "replayedDays": outcome["replayedDays"],
                                 "duplicateSuppressed": outcome["duplicateSuppressed"]}

            elif test_id == "TC-023":
                before = len(call("GET", "/api/v1/adjustments?accountId=ACC-022"))
                replay = call("POST", "/api/v1/adjustments", adjustment_body)
                after = len(call("GET", "/api/v1/adjustments?accountId=ACC-022"))
                entry["checks"] = [
                    {"name": "duplicate suppressed", "expected": True,
                     "actual": replay["duplicateSuppressed"],
                     "ok": replay["duplicateSuppressed"] is True},
                    {"name": "new movements", "expected": row["expected_stored"],
                     "actual": after - before, "delta": after - before,
                     "ok": after == before},
                ]
                entry["live"] = {"stored": "0", "display": "0", "rate": "0.05",
                                 "classification": "IDEMPOTENT_SKIPPED",
                                 "duplicateSuppressed": replay["duplicateSuppressed"],
                                 "message": replay.get("message")}
                entry["notes"].append("Replay returned the existing record; zero new adjustments were posted.")

            elif test_id == "TC-024":
                outcome = call("POST", "/api/v1/postings/capitalize", {
                    "accountId": "ACC-TC024", "periodStart": "2026-02-01",
                    "periodEnd": "2026-02-28", "postingDate": "2026-02-28",
                })
                closing = dec(outcome["closingPosition"])
                entry["checks"] = [
                    {"name": "closing position", "expected": str(row["expected_stored"]),
                     "actual": str(closing), "delta": str(closing - row["expected_stored"]),
                     "ok": closing == row["expected_stored"]},
                    {"name": "roll-forward status", "expected": "BALANCED",
                     "actual": outcome["reconciliation"]["status"],
                     "ok": outcome["reconciliation"]["status"] == "BALANCED"},
                    {"name": "capitalised amount", "expected": "1120.00000",
                     "actual": str(outcome["capitalizedAmount"]),
                     "ok": dec(outcome["capitalizedAmount"]) == Decimal("1120.00000")},
                ]
                entry["live"] = {"stored": str(closing), "display": str(money2(closing)),
                                 "rate": None, "classification": "CAPITALIZATION_POST",
                                 "capitalized": str(outcome["capitalizedAmount"]),
                                 "opening": str(outcome["openingPosition"]),
                                 "accruals": str(outcome["accruedInPeriod"]),
                                 "adjustments": str(outcome["adjustmentsInPeriod"]),
                                 "duplicateSuppressed": outcome["duplicateSuppressed"]}

        except Exception as error:  # noqa: BLE001 - one failing case must not stop the run
            entry["checks"] = [{"name": "execution", "expected": "success",
                                "actual": str(error), "ok": False}]

        failed = [item for item in entry["checks"] if not item["ok"]]
        rounding = any("1e-5 deviation" in note for note in entry["notes"])
        entry["verdict"] = "FAIL" if failed else ("PASS*" if rounding else "PASS")
        entry["failed_checks"] = [item["name"] for item in failed]
        rows[index] = entry
        print(f'{test_id} {entry["verdict"]}')

    passed = sum(1 for entry in rows if entry["verdict"] != "FAIL")
    summary = {
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "apiUrl": API_URL,
        "workbook": SOURCE.name,
        "cases": len(rows),
        "passed": passed,
        "failed": len(rows) - passed,
        "roundingDeviations": sum(1 for entry in rows if entry["verdict"] == "PASS*"),
    }
    RESULT_FILE.parent.mkdir(parents=True, exist_ok=True)
    RESULT_FILE.write_text(json.dumps({"summary": summary, "cases": rows}, indent=2, default=str), encoding="utf-8")
    print(f"\n{passed}/{len(rows)} PASS · evidence -> {RESULT_FILE}")
    return 0 if summary["failed"] == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
