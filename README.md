# OBS Credit Interest Engine

HSBC-branded implementation of the OBS Credit Interest functional specification, built spec-first
(SDD) and test-first (TDD). The repository contains the functional-reasoning specification pack, a
Spring Boot interest engine, a React operations console, golden test suites, Playwright UI evidence and
a generated Excel evidence workbook.

Repository: <https://github.com/Lwiky/cds-obs-interest-enginee> — *obs-interest-enginee generate by
codebuddy and deepseek model* (DeepSeek-V4.1-Flash).

New to the codebase? Start with [`docs/source-code-guide.md`](docs/source-code-guide.md) for a map of
the backend, frontend, database scripts and end-to-end test scripts.

| Layer | Technology | Location |
|---|---|---|
| Specification pack | Markdown, OpenAPI 3.1, Gherkin | `docs/spec/` |
| Database scripts | H2 DDL + seed snapshot | `backend/src/main/resources/db/` |
| Change proposal | OpenSpec (archived 2026-12-09) | `openspec/changes/archive/2026-12-09-add-credit-interest-engine/` |
| Interest engine | Java 21 (built with JDK 26), Spring Boot 3.5.6, H2 2.2.224 | `backend/` |
| Operations console | React 18, TypeScript, Vite 6 | `frontend/` |
| Golden evidence | JUnit, Vitest, Playwright, Python | `backend/`, `frontend/`, `tools/`, `evidence/` |

## Quick start

Prerequisites: JDK 21+ (the build host uses `/opt/homebrew/opt/openjdk`, which is not on `PATH`),
Maven, Node 20+, Python 3.11+ with `openpyxl` and `Pillow`.

```bash
# 1. Build and run the engine (defaults to port 8091)
cd backend
JAVA_HOME=/opt/homebrew/opt/openjdk mvn -q -DskipTests package
java -jar target/interest-engine-1.0.0.jar
# health: http://localhost:8091/api/v1/health

# 2. In another terminal, run the console (defaults to port 5180)
cd frontend
npm install
VITE_API_BASE=http://localhost:8091 npm run dev
# console: http://localhost:5180
```

The engine exposes permissive CORS for loopback origins so the separately served SPA can call
`/api/v1/**`. Override the API base with `VITE_API_BASE`; the client falls back to
`http://localhost:8091`.

## Verification

```bash
cd backend
JAVA_HOME=/opt/homebrew/opt/openjdk mvn -q test          # 65 tests

cd frontend
npm run build                                           # tsc + vite production build
npm test                                                # 21 Vitest/RTL tests
```

## Run the full end-to-end suite

With the jar built and frontend dependencies installed, one command starts a fresh in-memory
engine and the console, runs every golden suite, and rebuilds both Excel workbooks:

```bash
tools/run_e2e.sh                                    # ports 8091 + 5180
API_PORT=8094 CONSOLE_PORT=5182 tools/run_e2e.sh    # if default ports are busy
```

The script restarts the engine between stateful suites (REST goldens, 26-case runner, UI capture) so
each sees a clean seeded database. To reuse already-running servers:

```bash
API_URL=http://localhost:8091 CONSOLE_URL=http://localhost:5180 tools/run_e2e.sh
```

## Database scripts

Runtime schema comes from Hibernate (`ddl-auto`) and seed data from `GoldenDataSeeder` /
`GoldenFixtures`. A reproducible H2 SQL snapshot is committed under
`backend/src/main/resources/db/`:

- `schema.sql` — DDL for the 9 tables (constraints and index included).
- `seed.sql` — golden fixture rows (27 account profiles, 19 schemes, 36 tier cells, 7 fixings,
  2 TC-024 accruals, 1 TC-024 adjustment).
- `README.md` — loading and regeneration instructions; `tools/export_db_scripts.py` re-exports both
  files from a running seeded instance.

`DatabaseScriptTest` loads the two scripts into an empty in-memory H2 database and asserts the row
counts and fixture values.

## Regenerate the evidence pack

With the engine on 8091 and the console on 5180 running:

```bash
# 1. UI screenshots and verdicts for every calculation sub-case and console page
cd frontend
CONSOLE_URL=http://localhost:5180 API_URL=http://localhost:8091 node e2e/ui_golden.mjs
# -> evidence/e2e/*.png and evidence/ui_results.json

# 2. REST golden assertions against a clean, in-memory instance
#    (the persistent file ledger keeps prior capitalisations, so TC-024 needs a fresh state)
cd ../backend
java -jar target/interest-engine-1.0.0.jar --server.port=8092 --spring.profiles.active=evidence
# in another terminal:
cd ..
API_URL=http://localhost:8092 python3 tools/api_golden.py
# -> evidence/api_results.json

# 3. Build the Excel workbook
python3 tools/build_report.py
# -> evidence/OBS_Credit_Interest_Test_Evidence.xlsx
```

Stop the port-8092 evidence instance when the run is complete. The workbook embeds 38 screenshot
thumbnails (7 console pages + 31 calculation sub-cases) and reads both JSON result files, so regenerate
them first if they are missing. Raw screenshots and JSON files are ignored by git; the workbook is kept.

## Run the 26-case source workbook

`OBS_Credit_Interest_Calculation_26_Test_Case_Evidences.xlsx` is the supplied 26-case sheet. Its rows
are executed against live instances, screenshotted, and merged into a report workbook.

```bash
# 1. Fresh API instance for numeric verification
cd backend
java -jar target/interest-engine-1.0.0.jar --server.port=8092 --spring.profiles.active=evidence

# 2. Fresh engine + console for screenshot evidence
#    (separate terminals; the console reads VITE_API_BASE)
java -jar target/interest-engine-1.0.0.jar --server.port=8093 --spring.profiles.active=evidence
cd ../frontend
VITE_API_BASE=http://localhost:8093 npx vite --port 5181 --strictPort

# 3. Execute and capture
cd ..
API_URL=http://localhost:8092 python3 tools/run_workbook_26.py
CONSOLE_URL=http://localhost:5181 API_URL=http://localhost:8093 \
  node frontend/e2e/workbook_26_ui.mjs
python3 tools/build_workbook_26_report.py
# -> OBS_Credit_Interest_Calculation_26_Test_Case_Report.xlsx
```

The report keeps the original three sheets and adds `Live Summary`, `Corrections & Deviations`,
`Live Execution Report` and `Screenshot Evidence` (26 embedded PNGs). `PASS*` marks a 0.00001
difference where the workbook rounds to five decimals and the engine truncates per FR-07
(TC-007, TC-009, TC-025).

## Latest results

| Suite | Result |
|---|---|
| Backend JUnit (domain, precision, day count, API integration, database scripts) | 65 / 65 pass |
| Frontend Vitest/RTL (formatting, oracle verdict, breakdown) | 21 / 21 pass |
| Playwright UI (31 calculation sub-cases + 7 console pages) | 31 / 31 PASS |
| REST golden runner (calculation, adjustment replay, capitalisation) | 34 / 34 PASS |
| Golden scenarios / functional requirements | 26 / 26 scenarios · FR-01 … FR-11 |

## API surface

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/health`, `GET /api/v1/contract`, `GET /api/v1/scenarios` | Liveness, published contract, 26-preset registry |
| `POST /api/v1/interest/calculate`, `POST /api/v1/interest/eod` | FR-01…FR-08 calculation; EOD persistence |
| `GET /api/v1/ledger/{accountId}`, `GET /api/v1/reconciliation/{accountId}` | Accruals, journal, postings, roll-forward proof |
| `GET/POST /api/v1/adjustments` | Backdated delta journal with idempotent replay |
| `GET/POST /api/v1/postings`, `POST /api/v1/postings/capitalize` | Instruction ledger and period capitalisation |
| `GET /api/v1/schemes`, `/schemes/{id}/tiers`, `/fixings`, `/accounts`, `/profiles/{id}` | Pricing configuration |
| `GET /api/v1/dashboard/summary`, `GET /api/v1/audit` | Operational posture and append-only audit |

The full contract lives in `docs/spec/openapi.yaml` (also served from the engine resources).

## Specification and design

- `docs/spec/requirements.md` — FR-01…FR-11 and goals G-01…G-06.
- `docs/spec/domain-model.md` — entities, aggregates and the precision chain.
- `docs/spec/decisions.md` — decisions D01–D15 plus calibrations C-01…C-06.
- `docs/spec/traceability.md` — requirement → golden case → automated test → UI surface.
- `docs/spec/acceptance/` — Gherkin features for categories A–E, NCI and the ledger.
- `openspec/changes/archive/2026-12-09-add-credit-interest-engine/` — archived proposal, design, tasks and capability specs; the merged capabilities live under `openspec/specs/`.

### Notable implementation decisions

- Monetary arithmetic uses `BigDecimal` only: `trunc14` intermediate factors, `trunc5` stored accrual,
  half-up 2 dp display. No floating point in money paths.
- Day option **A** uses an analytic 30/360 path because the mandated factor path yields `499.99999`
  for TC-012 instead of the specified `500.00000` (calibration C-01).
- Tier bands are contiguous closed cent intervals, so multi-step slicing reproduces TC-003 exactly.
- `CalcRequest.schedule` optionally pins a scheme per business date, which is how TC-016's weekend
  rate change is replayed over REST.
- Rates are decimal fractions (`0.07` = 7%); the console multiplies by 100 only for display.
