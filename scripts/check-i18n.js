#!/usr/bin/env node
/**
 * CI validation script for StockFlow i18n dictionaries.
 *
 * Exits with code 1 if:
 * - am-ET.ts is missing any key from en.ts (except intentionally English-only test keys)
 * - am-ET.ts has extra keys not present in en.ts
 * - any value in en.ts or am-ET.ts is empty
 * - any value in am-ET.ts is identical to English (outside the explicit allowlist)
 * - placeholders ({{param}}) do not match between en.ts and am-ET.ts
 */

const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
const ts = require(path.join(ROOT, 'frontend', 'node_modules', 'typescript'));

const EN_FILE = path.join(ROOT, 'frontend', 'src', 'i18n', 'dictionaries', 'en.ts');
const AM_FILE = path.join(ROOT, 'frontend', 'src', 'i18n', 'dictionaries', 'am-ET.ts');

// Intentionally absent from am-ET.ts (verified by src/__tests__/i18n.test.tsx fallback test)
const MISSING_ALLOWLIST = new Set([
  'errors.fallbackOnly',
]);

// Brand names, acronyms, routes, and technical identifiers allowed to match English verbatim
const IDENTICAL_VALUE_ALLOWLIST = new Set([
  'StockFlow',
  'StockFlow Trading PLC',
  'SKU',
  'BOM',
  'COGS',
  'VAT (15%)',
  'VAT ({{rate}}%)',
  'VAT (0%)',
  '→',
  'SO-000123',
  'NEXT_PUBLIC_APP_NAME',
  'AI_ASSISTANT_USE',
  'FINANCIAL_REPORT_VIEW',
  '/reports/financial',
  '/reports/sales',
  '/reports/purchases',
  '/reports/inventory-value',
  '/reports/inventory',
  '/finance/profit-loss',
]);

function loadDict(filePath, exportName) {
  const src = fs.readFileSync(filePath, 'utf8');
  const js = ts.transpileModule(src, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 },
  }).outputText;
  const mod = { exports: {} };
  new Function('exports', 'module', 'require', js)(mod.exports, mod, () => ({}));
  return mod.exports[exportName];
}

function flatten(obj, prefix = '') {
  const res = {};
  for (const [k, v] of Object.entries(obj)) {
    const key = prefix ? `${prefix}.${k}` : k;
    if (v && typeof v === 'object') Object.assign(res, flatten(v, key));
    else res[key] = v;
  }
  return res;
}

function extractPlaceholders(str) {
  const matches = String(str).match(/\{\{[^}]+\}\}/g) || [];
  return [...new Set(matches)].sort();
}

function main() {
  const en = flatten(loadDict(EN_FILE, 'en'));
  const am = flatten(loadDict(AM_FILE, 'amET'));

  const missingInAm = [];
  const extraInAm = [];
  const emptyValues = [];
  const identicalValues = [];
  const placeholderMismatches = [];

  for (const [k, enVal] of Object.entries(en)) {
    if (!enVal || !String(enVal).trim()) {
      emptyValues.push(`en:${k}`);
    }
    if (MISSING_ALLOWLIST.has(k)) continue;
    if (!(k in am)) {
      missingInAm.push(k);
      continue;
    }
    const amVal = am[k];
    if (!amVal || !String(amVal).trim()) {
      emptyValues.push(`am-ET:${k}`);
      continue;
    }
    if (amVal === enVal && !IDENTICAL_VALUE_ALLOWLIST.has(String(enVal).trim())) {
      identicalValues.push(`${k} = ${JSON.stringify(enVal)}`);
    }
    const enPh = extractPlaceholders(enVal);
    const amPh = extractPlaceholders(amVal);
    if (JSON.stringify(enPh) !== JSON.stringify(amPh)) {
      placeholderMismatches.push(`${k}: en=${JSON.stringify(enPh)} am-ET=${JSON.stringify(amPh)}`);
    }
  }

  for (const k of Object.keys(am)) {
    if (!(k in en)) extraInAm.push(k);
  }

  console.log(`i18n check: en=${Object.keys(en).length} keys, am-ET=${Object.keys(am).length} keys`);
  console.log(`  Missing in am-ET:       ${missingInAm.length}`);
  console.log(`  Extra in am-ET:         ${extraInAm.length}`);
  console.log(`  Empty values:           ${emptyValues.length}`);
  console.log(`  Identical to English:   ${identicalValues.length}`);
  console.log(`  Placeholder mismatches: ${placeholderMismatches.length}`);

  const hasError =
    missingInAm.length > 0 ||
    extraInAm.length > 0 ||
    emptyValues.length > 0 ||
    identicalValues.length > 0 ||
    placeholderMismatches.length > 0;

  if (hasError) {
    if (missingInAm.length) console.error('\nMissing in am-ET:\n  ' + missingInAm.join('\n  '));
    if (extraInAm.length) console.error('\nExtra in am-ET:\n  ' + extraInAm.join('\n  '));
    if (emptyValues.length) console.error('\nEmpty values:\n  ' + emptyValues.join('\n  '));
    if (identicalValues.length) console.error('\nIdentical to English:\n  ' + identicalValues.join('\n  '));
    if (placeholderMismatches.length) console.error('\nPlaceholder mismatches:\n  ' + placeholderMismatches.join('\n  '));
    process.exit(1);
  }

  console.log('PASS: All i18n checks passed.');
}

main();
