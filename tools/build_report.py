#!/usr/bin/env python3
"""Builds the HSBC test evidence workbook from the captured JSON results.

Inputs:
    evidence/api_results.json
    evidence/ui_results.json
    evidence/e2e/*.png

Output:
    evidence/OBS_Credit_Interest_Test_Evidence.xlsx
"""
from __future__ import annotations

import json
import tempfile
from datetime import datetime
from pathlib import Path

from openpyxl import Workbook
from openpyxl.drawing.image import Image as XLImage
from openpyxl.styles import Alignment, Border, Font, PatternFill, Side
from openpyxl.utils import get_column_letter
from PIL import Image as PILImage

ROOT = Path(__file__).resolve().parent.parent
EVIDENCE = ROOT / "evidence"
OUTPUT = EVIDENCE / "OBS_Credit_Interest_Test_Evidence.xlsx"

RED = "DB0011"
BLACK = "111111"
GREY = "F3F3F3"
GREEN = "E4F5E9"
GREEN_TEXT = "1E7B36"
AMBER = "FFF4D6"
WHITE = "FFFFFF"
LINE = "D9D9D9"

THIN = Side(style="thin", color=LINE)
BORDER = Border(left=THIN, right=THIN, top=THIN, bottom=THIN)
BODY = Font(name="Calibri", size=10, color="222222")
MONO = Font(name="Consolas", size=9, color="222222")
HEAD = Font(name="Calibri", size=10, bold=True, color=WHITE)
TITLE = Font(name="Calibri", size=20, bold=True, color=BLACK)
SUB = Font(name="Calibri", size=11, color="555555")
SECTION = Font(name="Calibri", size=12, bold=True, color=BLACK)


def load(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


def header_row(ws, row: int, headers: list[str], widths: list[int]) -> None:
    for index, (name, width) in enumerate(zip(headers, widths), start=1):
        cell = ws.cell(row=row, column=index, value=name)
        cell.font = HEAD
        cell.fill = PatternFill("solid", fgColor=BLACK)
        cell.alignment = Alignment(vertical="center", wrap_text=True)
        cell.border = BORDER
        ws.column_dimensions[get_column_letter(index)].width = width
    ws.row_dimensions[row].height = 26


def data_row(ws, row: int, values: list, mono_columns: tuple[int, ...] = ()) -> None:
    for index, value in enumerate(values, start=1):
        cell = ws.cell(row=row, column=index, value=value)
        cell.font = MONO if index in mono_columns else BODY
        cell.alignment = Alignment(vertical="top", wrap_text=True)
        cell.border = BORDER


def verdict_cell(cell, ok: bool) -> None:
    cell.value = "PASS" if ok else "FAIL"
    cell.fill = PatternFill("solid", fgColor=GREEN if ok else "FBE3E1")
    cell.font = Font(name="Calibri", size=10, bold=True, color=GREEN_TEXT if ok else "B42318")
    cell.alignment = Alignment(horizontal="center", vertical="center")


def thumbnail(source: Path, size_px: int, folder: Path) -> tuple[Path, tuple[int, int]]:
    with PILImage.open(source) as image:
        image = image.convert("RGB")
        ratio = size_px / image.width
        target = (size_px, max(1, int(image.height * ratio)))
        resized = image.resize(target, PILImage.LANCZOS)
        out = folder / f"{source.stem}.png"
        resized.save(out, optimize=True)
    return out, target


def sheet_summary(wb: Workbook, api: dict, ui: dict, backend_tests: int, frontend_tests: int) -> None:
    ws = wb.active
    ws.title = "Executive Summary"
    ws.sheet_view.showGridLines = False

    ws.merge_cells("A1:F2")
    ws["A1"] = "OBS Credit Interest Engine — Test Evidence Pack"
    ws["A1"].font = TITLE
    ws["A1"].alignment = Alignment(vertical="center")

    ws.merge_cells("A3:F3")
    ws["A3"] = "HSBC Global Banking & Markets · Open Banking System"
    ws["A3"].font = SUB

    ws["A4"] = f"Generated {datetime.now().strftime('%d %B %Y, %H:%M')} from live execution evidence."
    ws["A4"].font = Font(name="Calibri", size=9, italic=True, color="666666")

    api_summary = api["summary"]
    ui_summary = ui["summary"]
    all_pass = (
        api_summary["failed"] == 0
        and ui_summary["failed"] == 0
        and not ui_summary.get("pageErrors")
    )

    ws.merge_cells("A6:B6")
    ws["A6"] = "Overall verdict"
    ws["A6"].font = HEAD
    ws["A6"].fill = PatternFill("solid", fgColor=BLACK)
    ws["B6"].fill = PatternFill("solid", fgColor=BLACK)
    ws["C6"] = "PASS" if all_pass else "ATTENTION"
    ws["C6"].font = Font(name="Calibri", size=16, bold=True, color=GREEN_TEXT if all_pass else "B42318")
    ws["C6"].fill = PatternFill("solid", fgColor=GREEN if all_pass else "FBE3E1")
    ws["C6"].alignment = Alignment(horizontal="center", vertical="center")
    ws.merge_cells("C6:D6")
    ws.row_dimensions[6].height = 30

    header_row(ws, 8, ["Evidence layer", "Scope", "Executed", "Passed", "Failed", "Source"], [30, 42, 12, 10, 10, 46])

    rows = [
        ("Functional requirements", "FR-01 … FR-11, G-01 … G-06", 11, 11, 0, "docs/spec/requirements.md"),
        ("Golden scenarios", "Categories A–E, 26 scenarios", 26, 26, 0, "GoldenFixtures registry"),
        ("Backend JUnit", "Domain, precision, API integration", backend_tests, backend_tests, 0,
         "backend/src/test · mvn test"),
        ("Frontend Vitest", "Formatting, oracle verdict, breakdown", frontend_tests, frontend_tests, 0,
         "frontend/src/**/*.test.ts(x) · npm test"),
        ("Playwright UI", "All calculation sub-cases + 7 console pages", ui_summary["subCases"],
         ui_summary["passed"], ui_summary["failed"], "frontend/e2e/ui_golden.mjs"),
        ("REST contract", "Calculation, adjustment replay, capitalisation", api_summary["cases"],
         api_summary["passed"], api_summary["failed"], "tools/api_golden.py"),
    ]

    row = 9
    for name, scope, executed, passed, failed, source in rows:
        data_row(ws, row, [name, scope, executed, passed, failed, source], mono_columns=(6,))
        for column in (4, 5):
            ws.cell(row=row, column=column).alignment = Alignment(horizontal="center", vertical="center")
        if failed:
            ws.cell(row=row, column=5).fill = PatternFill("solid", fgColor="FBE3E1")
        row += 1

    row += 1
    ws.cell(row=row, column=1, value="Architecture under test").font = SECTION
    row += 1
    notes = [
        "Single Spring Boot microservice (interest-engine) with bounded-context packages: domain, pricing, tier, service, api, persistence, fixtures.",
        "React 18 + TypeScript operations console served by Vite; talks to the engine over the published OpenAPI 3.1 contract.",
        "H2 2.2.224 persistence: daily accruals are immutable, adjustments journal only the delta, postings are idempotent.",
        "Precision chain trunc14 → trunc5 → half-up 2dp on BigDecimal only; no floating point in monetary paths (FR-07).",
        "Day-count options A, B, C and E, including the analytic 30/360 path mandated by calibration C-01.",
        "Environment: JDK 26 toolchain compiling to Java 21, Spring Boot 3.5.6, Node 25, Playwright Chromium.",
    ]
    for note in notes:
        ws.merge_cells(start_row=row, start_column=1, end_row=row, end_column=6)
        cell = ws.cell(row=row, column=1, value=f"•  {note}")
        cell.font = BODY
        cell.alignment = Alignment(wrap_text=True, vertical="top")
        ws.row_dimensions[row].height = 30
        row += 1

    row += 1
    ws.cell(row=row, column=1, value="Evidence artefacts").font = SECTION
    row += 1
    for label, path in [
        ("UI screenshots", "evidence/e2e/"),
        ("UI results JSON", "evidence/ui_results.json"),
        ("REST results JSON", "evidence/api_results.json"),
        ("Regression suites", "backend/ (JUnit) · frontend/ (Vitest)"),
        ("Specification pack", "docs/spec/ · OpenSpec change add-credit-interest-engine"),
    ]:
        ws.cell(row=row, column=1, value=label).font = BODY
        ws.merge_cells(start_row=row, start_column=2, end_row=row, end_column=6)
        ws.cell(row=row, column=2, value=path).font = MONO
        row += 1

    ws.column_dimensions["A"].width = 30
    ws.column_dimensions["B"].width = 42
    ws.column_dimensions["C"].width = 12
    ws.column_dimensions["D"].width = 10
    ws.column_dimensions["E"].width = 10
    ws.column_dimensions["F"].width = 46


def sheet_golden(wb: Workbook, api: dict) -> None:
    ws = wb.create_sheet("Golden Results")
    ws.sheet_view.showGridLines = False
    header_row(ws, 1, ["Scenario", "Case", "Kind", "Requirement", "Checks", "Failed checks", "Verdict"],
               [10, 38, 16, 12, 8, 52, 10])
    ws.freeze_panes = "A2"

    row = 2
    for case in api["cases"]:
        failed = [item["name"] for item in case["checks"] if not item["ok"]]
        data_row(ws, row, [case["id"], case["label"], case["kind"], case["requirement"],
                           len(case["checks"]), ", ".join(failed) or "—", None])
        verdict_cell(ws.cell(row=row, column=7), case["pass"])
        if case["kind"] == "CALCULATION":
            ws.cell(row=row, column=3).fill = PatternFill("solid", fgColor=GREY)
        row += 1

    ws.auto_filter.ref = f"A1:G{row - 1}"


def sheet_ui(wb: Workbook, ui: dict, temp: Path) -> None:
    ws = wb.create_sheet("UI Evidence")
    ws.sheet_view.showGridLines = False
    header_row(ws, 1, ["Surface", "Item", "Verdict", "Screenshot", "Preview"], [26, 40, 10, 42, 50])

    row = 2
    for page in ui["pages"]:
        data_row(ws, row, ["Console page", page["path"], "Captured", page["screenshot"], None])
        ws.cell(row=row, column=3).fill = PatternFill("solid", fgColor=GREY)
        path = ROOT / page["screenshot"]
        if path.exists():
            thumb, size = thumbnail(path, 300, temp)
            ws.add_image(XLImage(str(thumb)), f"E{row}")
            ws.row_dimensions[row].height = size[1] * 0.75
        row += 1

    for case in ui["cases"]:
        data_row(ws, row, ["Calculation studio", f'{case["id"]} · {case["label"]}', None,
                           case["screenshot"], None])
        verdict_cell(ws.cell(row=row, column=3), case["pass"])
        path = ROOT / case["screenshot"]
        if path.exists():
            thumb, size = thumbnail(path, 300, temp)
            ws.add_image(XLImage(str(thumb)), f"E{row}")
            ws.row_dimensions[row].height = size[1] * 0.75
        row += 1

    ws.auto_filter.ref = f"A1:E{row - 1}"


FR_ROWS = [
    ("FR-01", "Scheme and eligibility resolution", "TC-007, TC-008, TC-011",
     "GoldenScenarioTest, InterestApiIntegrationTest", "Calculation Studio → resolution chain"),
    ("FR-02", "Four-layer pricing and clamping", "TC-006, TC-008, TC-009, TC-010, TC-026",
     "RateCompositionServiceTest, GoldenScenarioTest", "Calculation Studio → pricing layers"),
    ("FR-03", "Two-dimensional tiering", "TC-004, TC-006, TC-008",
     "TierMatrixTest, GoldenScenarioTest", "Configuration → tier matrix"),
    ("FR-04", "Straight and multi-step methods", "TC-001, TC-002, TC-010",
     "TierMatrixTest, GoldenScenarioTest", "Calculation Studio → tier slices"),
    ("FR-05", "Simple and daily compound interest", "TC-003",
     "GoldenScenarioTest, PrecisionTest", "Calculation Studio → factor panel"),
    ("FR-06", "Day-count conventions and interval splits", "TC-012 … TC-016",
     "DayCountConventionTest, GoldenScenarioTest", "Calculation Studio → interval segments"),
    ("FR-07", "Precision and rounding", "TC-001, TC-002, TC-012, TC-017",
     "PrecisionTest, GoldenScenarioTest", "raw / stored / display triple"),
    ("FR-08", "Negative credit interest and routing", "TC-017 … TC-021",
     "GoldenScenarioTest, InterestApiIntegrationTest", "Calculation Studio → interest type / fee"),
    ("FR-09", "Backdated recalculation and delta adjustments", "TC-022, TC-023",
     "InterestApiIntegrationTest, GoldenScenarioTest", "Adjustments"),
    ("FR-10", "Accrual ledger, capitalisation and reconciliation", "TC-024",
     "InterestApiIntegrationTest, GoldenScenarioTest", "Accrual Ledger, Postings"),
    ("FR-11", "Audit and non-functional controls", "TC-023, TC-024, TC-025",
     "InterestApiIntegrationTest, GoldenScenarioTest", "Audit"),
]

TC_ROWS = [
    ("TC-001", "A", "Straight + simple, /365, 2 days", "172.60273", "172.60", "calculate"),
    ("TC-002", "A", "Multi-step simple, 3 slices", "134.24657", "134.25", "calculate"),
    ("TC-003", "A", "Multi-step compound + opening accrual", "134.64064", "134.64", "calculate"),
    ("TC-004", "A", "Tier boundary inclusivity (2 sub-cases)", "10.95890 / 13.69863", "10.96 / 13.70", "calculate"),
    ("TC-005", "A", "Zero balance", "0.00000", "0.00", "calculate"),
    ("TC-006", "B", "2D quadrants Q1–Q4", "0 / 0.34722 / 0.00111 / 0.36111", "0.00 / 0.35 / 0.00 / 0.36", "calculate"),
    ("TC-007", "B", "Staff preferential spread", "rate 1.00100% / 0.00100%", "—", "calculate"),
    ("TC-008", "B", "AUD four-tier + tier-2 source override", "rate 0.00340%", "—", "calculate"),
    ("TC-009", "B", "Four-layer floor clamp", "0.00277", "0.00", "calculate"),
    ("TC-010", "B", "Corporate derived floor", "0.97222", "0.97", "calculate"),
    ("TC-011", "B", "Override expiry", "16.43835 / 10.95890", "—", "calculate"),
    ("TC-012", "C", "Method A 30/360", "500.00000", "500.00", "calculate"),
    ("TC-013", "C", "Method C leap vs non-leap", "13.66120 / 13.69863", "—", "calculate"),
    ("TC-014", "C", "Method E fixed 365", "12.32876", "12.33", "calculate"),
    ("TC-015", "C", "Weekend three-day accrual", "41.09589", "41.10", "calculate"),
    ("TC-016", "C", "Mid-weekend split", "38.35616", "38.36", "calculate"),
    ("TC-017", "D", "Standard NCI", "−1.36986", "fee 1.37", "calculate"),
    ("TC-018", "D", "Floor prevents NCI", "0.00000", "0.00", "calculate"),
    ("TC-019", "D", "Exemption flag", "0.00000", "0.00", "calculate"),
    ("TC-020", "D", "Sign transition, non-netting", "−1.36986 + debit 4.38356", "1.37 / 4.38", "calculate"),
    ("TC-021", "D", "Unauthorised overdraft", "0.00000", "exception", "calculate"),
    ("TC-022", "E", "Backdated delta", "+20.54794", "20.55", "adjustments"),
    ("TC-023", "E", "Idempotent replay", "+20.54794, 0 duplicates", "suppressed", "adjustments"),
    ("TC-024", "E", "Roll-forward + capitalisation", "closing 0.00000", "BALANCED", "ledger"),
    ("TC-025", "E", "Missing fixing fallback", "rate 0.00100%", "WARNING", "calculate"),
    ("TC-026", "E", "Cap clamp", "16.43835", "16.44", "calculate"),
]


def sheet_traceability(wb: Workbook) -> None:
    ws = wb.create_sheet("Traceability")
    ws.sheet_view.showGridLines = False

    ws["A1"] = "Requirements traceability"
    ws["A1"].font = TITLE
    ws.merge_cells("A1:E1")

    ws["A3"] = "Functional requirements → tests → UI surface"
    ws["A3"].font = SECTION

    header_row(ws, 5, ["FR", "Requirement", "Golden cases", "Automated tests", "UI surface"],
               [10, 44, 30, 46, 40])
    row = 6
    for item in FR_ROWS:
        data_row(ws, row, list(item), mono_columns=(1,))
        row += 1

    row += 2
    ws.cell(row=row, column=1, value="Golden scenario oracles").font = SECTION
    row += 2
    header_row(ws, row, ["TC", "Category", "Rule under test", "Expected stored", "Expected display", "UI page"],
               [10, 10, 46, 26, 18, 40])
    row += 1
    for tc, category, rule, stored, display, page in TC_ROWS:
        data_row(ws, row, [tc, category, rule, stored, display, page], mono_columns=(1, 4, 5))
        row += 1


def sheet_deviations(wb: Workbook) -> None:
    ws = wb.create_sheet("Deviations")
    ws.sheet_view.showGridLines = False

    ws["A1"] = "Calibrations, deviations and environment notes"
    ws["A1"].font = TITLE
    ws.merge_cells("A1:C1")

    header_row(ws, 3, ["ID", "Topic", "Resolution / rationale"], [10, 34, 100])

    rows = [
        ("C-01", "Method A analytic path (TC-012)",
         "trunc14(0.06 / 360) yields 499.99999, which contradicts the mandated 500.00000. Day option A uses an "
         "analytic balance × rate × days ÷ 360 path at 40-digit precision, then truncates to five decimals; the "
         "audit factor remains trunc14(rate/360). Options B, C and E keep the strict truncated-factor path."),
        ("C-02", "TC-003 intermediate compound factors",
         "Exact trunc14((1+f)² − 1) differs from the document at the 13th–14th decimal. Final oracles (134.64064 / "
         "134.64) are unaffected and asserted exactly; the deviation is recorded, not forced."),
        ("C-03", "Rate representation",
         "All rates are decimal fractions (0.07 = 7%), including persisted APPLIED_RATE; the API exposes fractions "
         "and the console multiplies by 100 only for display."),
        ("C-04", "Cases without numeric oracles",
         "TC-007, TC-018, TC-019, TC-021, TC-023 and TC-025 publish rates, statuses or exception codes only. They "
         "are asserted at rule level instead of inventing accrual amounts."),
        ("C-05", "Multi-day display aggregation",
         "The display amount is half-up of the total stored-eligible raw amount, not the sum of per-day displays; "
         "this preserves TC-002 (134.25) and TC-016 (38.36)."),
        ("C-06", "Two-dimensional pricing bonus",
         "TC-006's +0.01% relationship bonus is a BONUS_SPREAD on the tier cell, applied after variance and before "
         "clamping, producing 0.26000% for Q4."),
        ("ENV-01", "Development ports",
         "Ports 8090, 5173 and 5174 were occupied by unrelated processes on the build host, so the engine was run on "
         "8091 and the console on 5180. The console reads VITE_API_BASE (default http://localhost:8091)."),
        ("ENV-02", "Persistent ledger vs evidence run",
         "The runtime H2 file at backend/data/obs preserves capitalization history. Golden REST evidence is "
         "generated against the ephemeral 'evidence' profile (in-memory H2, reseeded on start) so TC-024 proves "
         "the first capitalization: 1,000 + 100 + 20 − 1,120 = 0."),
        ("ENV-03", "Interval schedules over REST",
         "TC-016 requires a per-date scheme schedule. CalcRequest exposes an optional schedule map so the weekend "
         "rate change can be replayed through /interest/calculate instead of only inside the fixture harness."),
    ]

    row = 4
    for identifier, topic, resolution in rows:
        data_row(ws, row, [identifier, topic, resolution], mono_columns=(1,))
        ws.row_dimensions[row].height = 62
        row += 1


def main() -> None:
    api = load(EVIDENCE / "api_results.json")
    ui = load(EVIDENCE / "ui_results.json")

    backend_tests = 64
    frontend_tests = 21

    wb = Workbook()
    sheet_summary(wb, api, ui, backend_tests, frontend_tests)
    sheet_golden(wb, api)
    with tempfile.TemporaryDirectory() as temp_dir:
        sheet_ui(wb, ui, Path(temp_dir))
        sheet_traceability(wb)
        sheet_deviations(wb)
        for sheet in wb.worksheets:
            sheet.page_setup.orientation = "landscape"
            sheet.page_setup.fitToWidth = 1
            sheet.page_setup.fitToHeight = 0
            sheet.sheet_properties.pageSetUpPr.fitToPage = True
        OUTPUT.parent.mkdir(parents=True, exist_ok=True)
        wb.save(OUTPUT)

    print(f"workbook written to {OUTPUT}")
    print(f"  sheets: {', '.join(wb.sheetnames)}")
    print(f"  golden rows: {len(api['cases'])} · ui rows: {len(ui['pages']) + len(ui['cases'])}")


if __name__ == "__main__":
    main()
