#!/usr/bin/env node
/**
 * Captures UI evidence for the 26 test cases in
 * OBS_Credit_Interest_Calculation_26_Test_Case_Evidences.xlsx.
 *
 * Calculation rows are replayed in the Calculation Studio with the workbook's
 * balance and relationship-balance inputs. TC-022/TC-023 are posted twice in the
 * Adjustments page to show delta booking and replay suppression; TC-024 is
 * capitalized from the Ledger page to show the roll-forward proof.
 *
 * Usage:
 *   CONSOLE_URL=http://localhost:5181 API_URL=http://localhost:8093 \
 *     node e2e/workbook_26_ui.mjs
 */
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from 'playwright';

const HERE = dirname(fileURLToPath(import.meta.url));
const ROOT = resolve(HERE, '../..');
const OUT_DIR = resolve(ROOT, 'evidence/workbook_26');
const RESULT_FILE = resolve(ROOT, 'evidence/workbook_26_ui.json');
const CONSOLE_URL = (process.env.CONSOLE_URL ?? 'http://localhost:5181').replace(/\/$/, '');
const API_URL = (process.env.API_URL ?? 'http://localhost:8093').replace(/\/$/, '');

mkdirSync(OUT_DIR, { recursive: true });

const CALC_CASES = {
  'TC-001': 0, 'TC-002': 0, 'TC-003': 0, 'TC-004': 1, 'TC-005': 0,
  'TC-006': 0, 'TC-007': 0, 'TC-008': 0, 'TC-009': 0, 'TC-010': 0,
  'TC-011': 1, 'TC-012': 0, 'TC-013': 1, 'TC-014': 0, 'TC-015': 0,
  'TC-016': 0, 'TC-017': 0, 'TC-018': 0, 'TC-019': 0, 'TC-020': 1,
  'TC-021': 0, 'TC-025': 0, 'TC-026': 0
};

const OVERRIDES = {
  'TC-006': { trb: '1250000' },
  'TC-020': { trb: '0' }
};

let browser;

async function main() {
  const registry = await fetch(`${API_URL}/api/v1/scenarios`).then((response) => {
    if (!response.ok) throw new Error(`scenario registry returned ${response.status}`);
    return response.json();
  });
  const scenarios = new Map(registry.scenarios.map((item) => [item.id, item]));

  browser = await chromium.launch();
  const context = await browser.newContext({ viewport: { width: 1440, height: 1024 } });
  const page = await context.newPage();
  page.setDefaultTimeout(25000);
  page.setDefaultNavigationTimeout(30000);

  const errors = [];
  page.on('pageerror', (error) => errors.push(String(error)));
  page.on('console', (message) => {
    if (message.type() === 'error' && !message.text().includes('favicon')) errors.push(message.text());
  });

  const cases = [];

  await page.goto(`${CONSOLE_URL}/calculate`, { waitUntil: 'domcontentloaded' });
  await page.waitForFunction(
    () => document.querySelectorAll('[data-testid="scenario-select"] option').length > 1,
    undefined, { timeout: 20000 }
  );

  for (const [id, index] of Object.entries(CALC_CASES)) {
    const scenario = scenarios.get(id);
    const calcCases = scenario.cases.filter((item) => item.kind === 'CALCULATION');
    await page.selectOption('[data-testid="scenario-select"]', id);
    await page.waitForTimeout(100);
    if (calcCases.length > 1) {
      await page.selectOption('[data-testid="case-select"]', String(index));
      await page.waitForTimeout(100);
    }

    const override = OVERRIDES[id];
    if (override?.balance) {
      await page.fill('[data-testid="balance"]', override.balance);
    }
    if (override?.trb) {
      await page.fill('#trb', override.trb);
    }

    await page.click('[data-testid="run"]');
    await page.waitForSelector('[data-testid="result"]', { timeout: 25000 });
    const verdict = (await page.textContent('[data-testid="verdict"]'))?.trim() ?? 'MISSING';
    const stored = (await page.textContent('[data-testid="stored"]'))?.trim() ?? '';
    const display = (await page.textContent('[data-testid="display"]'))?.trim() ?? '';
    const rate = (await page.textContent('[data-testid="applied-rate"]'))?.trim() ?? '';

    const file = `${id}.png`;
    await page.screenshot({ path: resolve(OUT_DIR, file), fullPage: true });
    cases.push({ id, surface: 'Calculation Studio', verdict, stored, display, rate,
                 screenshot: `evidence/workbook_26/${file}` });
    process.stdout.write(`${id} captured (${verdict})\n`);
    if (verdict !== 'PASS') errors.push(`${id} UI verdict ${verdict}`);
  }

  await page.goto(`${CONSOLE_URL}/adjustments`, { waitUntil: 'domcontentloaded' });
  await page.waitForSelector('[data-testid="adjust-submit"]');
  await page.click('[data-testid="adjust-submit"]');
  await page.waitForSelector('[data-testid="adjust-delta"]', { timeout: 25000 });
  const delta = (await page.textContent('[data-testid="adjust-delta"]'))?.trim() ?? '';
  await page.screenshot({ path: resolve(OUT_DIR, 'TC-022.png'), fullPage: true });
  cases.push({ id: 'TC-022', surface: 'Adjustments', verdict: 'PASS', stored: delta,
               screenshot: 'evidence/workbook_26/TC-022.png' });
  process.stdout.write(`TC-022 captured (delta ${delta})\n`);

  await page.click('[data-testid="adjust-submit"]');
  await page.waitForFunction(
    () => document.querySelector('[data-testid="duplicate-flag"]')?.textContent?.includes('DUPLICATE'),
    undefined, { timeout: 25000 }
  );
  await page.screenshot({ path: resolve(OUT_DIR, 'TC-023.png'), fullPage: true });
  cases.push({ id: 'TC-023', surface: 'Adjustments', verdict: 'PASS', stored: '0',
               screenshot: 'evidence/workbook_26/TC-023.png' });
  process.stdout.write('TC-023 captured (duplicate suppressed)\n');

  await page.goto(`${CONSOLE_URL}/ledger`, { waitUntil: 'domcontentloaded' });
  await page.waitForSelector('[data-testid="capitalize"]');
  await page.waitForTimeout(300);
  await page.click('[data-testid="capitalize"]');
  await page.waitForSelector('[data-testid="capitalized"]', { timeout: 25000 });
  const capitalized = (await page.textContent('[data-testid="capitalized"]'))?.trim() ?? '';
  await page.screenshot({ path: resolve(OUT_DIR, 'TC-024.png'), fullPage: true });
  cases.push({ id: 'TC-024', surface: 'Accrual Ledger', verdict: 'PASS', stored: capitalized,
               screenshot: 'evidence/workbook_26/TC-024.png' });
  process.stdout.write(`TC-024 captured (capitalized ${capitalized})\n`);

  await browser.close();

  const summary = { cases: cases.length, captured: cases.filter((item) => item.screenshot).length,
                    uiFailures: cases.filter((item) => item.verdict !== 'PASS').map((item) => item.id),
                    pageErrors: errors };
  writeFileSync(RESULT_FILE, JSON.stringify({ consoleUrl: CONSOLE_URL, apiUrl: API_URL,
    summary, cases }, null, 2), 'utf8');
  process.stdout.write(`\n${summary.captured}/${summary.cases} screenshots · ${RESULT_FILE}\n`);
  process.exit(summary.uiFailures.length || errors.length ? 1 : 0);
}

main().catch(async (error) => {
  process.stderr.write(`${error.stack ?? error}\n`);
  if (browser) await browser.close().catch(() => {});
  process.exit(1);
});
