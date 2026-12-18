#!/usr/bin/env node
/**
 * Golden-path UI evidence runner.
 *
 * Drives the HSBC operations console against a live interest-engine instance,
 * replays every calculation sub-case published by /api/v1/scenarios, asserts the
 * on-screen verdict matches the documented oracle, and captures a full-page
 * screenshot per sub-case plus one per console page.
 *
 * Usage:
 *   CONSOLE_URL=http://localhost:5180 API_URL=http://localhost:8091 \
 *     node e2e/ui_golden.mjs
 *
 * Output:
 *   evidence/e2e/*.png
 *   evidence/ui_results.json
 */
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from 'playwright';

const HERE = dirname(fileURLToPath(import.meta.url));
const ROOT = resolve(HERE, '../..');
const OUT_DIR = resolve(ROOT, 'evidence/e2e');
const RESULT_FILE = resolve(ROOT, 'evidence/ui_results.json');

const CONSOLE_URL = (process.env.CONSOLE_URL ?? 'http://localhost:5180').replace(/\/$/, '');
const API_URL = (process.env.API_URL ?? 'http://localhost:8091').replace(/\/$/, '');

mkdirSync(OUT_DIR, { recursive: true });

const PAGES = [
  { path: '/', name: '00-dashboard', waitFor: '.stat' },
  { path: '/calculate', name: '01-calculation-studio', waitFor: '[data-testid="run"]' },
  { path: '/ledger', name: '02-accrual-ledger', waitFor: '.page-title' },
  { path: '/adjustments', name: '03-adjustments', waitFor: '.page-title' },
  { path: '/postings', name: '04-postings', waitFor: '.page-title' },
  { path: '/configuration', name: '05-configuration', waitFor: '[data-testid="tier-table"]' },
  { path: '/audit', name: '06-audit', waitFor: '[data-testid="audit-table"]' }
];

function screenshotName(id, index) {
  return index === 0 ? `${id}.png` : `${id}-${index + 1}.png`;
}

let browser;

async function main() {
  const registry = await fetch(`${API_URL}/api/v1/scenarios`).then((response) => {
    if (!response.ok) {
      throw new Error(`scenario registry returned ${response.status}`);
    }
    return response.json();
  });

  browser = await chromium.launch();
  const context = await browser.newContext({ viewport: { width: 1440, height: 1024 }, deviceScaleFactor: 1 });
  const page = await context.newPage();
  page.setDefaultTimeout(20000);
  page.setDefaultNavigationTimeout(25000);

  const pageErrors = [];
  page.on('pageerror', (error) => pageErrors.push(String(error)));
  page.on('console', (message) => {
    if (message.type() === 'error' && !message.text().includes('favicon')) {
      pageErrors.push(message.text());
    }
  });

  const results = { startedAt: new Date().toISOString(), consoleUrl: CONSOLE_URL, apiUrl: API_URL, pages: [], cases: [] };

  for (const entry of PAGES) {
    await page.goto(`${CONSOLE_URL}${entry.path}`, { waitUntil: 'domcontentloaded' });
    if (entry.waitFor) {
      await page.waitForSelector(entry.waitFor, { timeout: 15000 });
    }
    await page.waitForTimeout(250);
    const file = resolve(OUT_DIR, `${entry.name}.png`);
    await page.screenshot({ path: file, fullPage: true });
    results.pages.push({ name: entry.name, path: entry.path, screenshot: `evidence/e2e/${entry.name}.png` });
    process.stdout.write(`page ${entry.path} captured\n`);
  }

  const calcScenarios = registry.scenarios.filter((scenario) =>
    scenario.cases.some((item) => item.kind === 'CALCULATION')
  );

  await page.goto(`${CONSOLE_URL}/calculate`, { waitUntil: 'domcontentloaded' });
  await page.waitForFunction(
    () => document.querySelectorAll('[data-testid="scenario-select"] option').length > 1,
    undefined,
    { timeout: 15000 }
  );

  for (const scenario of calcScenarios) {
    const cases = scenario.cases.filter((item) => item.kind === 'CALCULATION');
    await page.selectOption('[data-testid="scenario-select"]', scenario.id);
    await page.waitForTimeout(120);

    for (let index = 0; index < cases.length; index += 1) {
      if (cases.length > 1) {
        await page.selectOption('[data-testid="case-select"]', String(index));
        await page.waitForTimeout(120);
      }

      await page.click('[data-testid="run"]');
      await page.waitForSelector('[data-testid="result"]', { timeout: 20000 });

      const verdict = (await page.textContent('[data-testid="verdict"]'))?.trim() ?? 'MISSING';
      const stored = (await page.textContent('[data-testid="stored"]'))?.trim() ?? '';
      const display = (await page.textContent('[data-testid="display"]'))?.trim() ?? '';
      const rate = (await page.textContent('[data-testid="applied-rate"]'))?.trim() ?? '';

      const shot = screenshotName(scenario.id, index);
      await page.screenshot({ path: resolve(OUT_DIR, shot), fullPage: true });

      const expected = cases[index].expected ?? {};
      results.cases.push({
        id: scenario.id,
        label: cases[index].label,
        requirement: scenario.requirement,
        expectedStored: expected.stored ?? null,
        expectedDisplay: expected.display ?? null,
        expectedRate: expected.appliedRate ?? null,
        actualStored: stored,
        actualDisplay: display,
        actualRate: rate,
        verdict,
        pass: verdict === 'PASS',
        screenshot: `evidence/e2e/${shot}`
      });

      process.stdout.write(`${scenario.id}${cases.length > 1 ? `#${index + 1}` : ''} ${verdict}\n`);
      if (verdict !== 'PASS') {
        pageErrors.push(`${scenario.id} sub-case ${index + 1} rendered ${verdict}`);
      }
    }
  }

  await browser.close();

  const passed = results.cases.filter((item) => item.pass).length;
  results.summary = {
    scenarios: calcScenarios.length,
    subCases: results.cases.length,
    passed,
    failed: results.cases.length - passed,
    pages: results.pages.length,
    pageErrors
  };
  results.finishedAt = new Date().toISOString();
  writeFileSync(RESULT_FILE, JSON.stringify(results, null, 2), 'utf8');

  process.stdout.write(
    `\n${passed}/${results.cases.length} sub-cases PASS · ${results.pages.length} pages captured\n` +
      `evidence written to ${RESULT_FILE}\n`
  );
  process.exit(results.summary.failed > 0 || pageErrors.length > 0 ? 1 : 0);
}

main().catch(async (error) => {
  process.stderr.write(`${error.stack ?? error}\n`);
  if (browser) {
    await browser.close().catch(() => {});
  }
  process.exit(1);
});
