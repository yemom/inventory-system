#!/usr/bin/env node
/**
 * AST-based i18n extractor for React/TypeScript components.
 * Replaces hardcoded user-visible English strings in JSX, props, toast calls,
 * and hardcoded date formatting with useLocale() calls, and records all
 * extracted keys into scripts/extracted-keys.json.
 */

const fs = require('fs');
const path = require('path');
const ts = require('../frontend/node_modules/typescript');

const ROOT = path.resolve(__dirname, '..');
const FRONTEND_SRC = path.join(ROOT, 'frontend', 'src');
const EN_FILE = path.join(FRONTEND_SRC, 'i18n', 'dictionaries', 'en.ts');
const EXTRACTED_FILE = path.join(ROOT, 'scripts', 'extracted-keys.json');

const USER_ATTRS = new Set([
  'placeholder', 'title', 'label', 'alt', 'aria-label', 'description',
  'subtitle', 'helperText', 'emptyText', 'emptyMessage', 'confirmText',
  'cancelText', 'tooltip',
]);

const USER_PROPS = new Set([
  'label', 'title', 'header', 'placeholder', 'description', 'subtitle',
  'message', 'text', 'emptyText', 'emptyMessage', 'confirmText',
  'cancelText', 'tooltip',
]);

const IGNORE_EXACT = new Set([
  'StockFlow', 'ETB', 'Birr', 'SKU', 'ID', 'QR', 'API', 'VAT', 'TIN',
  'PDF', 'CSV', 'Excel', 'POS', 'CRM', 'HR', 'BI', 'JWT', 'GET', 'POST',
  'PUT', 'PATCH', 'DELETE', 'OK', 'N/A', 'ltr', 'rtl', 'en', 'am-ET', 'am',
  'Chapa',
]);

function loadEnDict() {
  const src = fs.readFileSync(EN_FILE, 'utf8');
  const js = ts.transpileModule(src, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText;
  const mod = { exports: {} };
  new Function('exports', 'module', 'require', js)(mod.exports, mod, () => ({}));
  return mod.exports.en;
}

function flatten(obj, prefix = '') {
  const res = {};
  for (const [k, v] of Object.entries(obj)) {
    const key = prefix ? prefix + '.' + k : k;
    if (v && typeof v === 'object') Object.assign(res, flatten(v, key));
    else res[key] = v;
  }
  return res;
}

const existingEn = flatten(loadEnDict());
const valueToExistingKey = new Map();
for (const [k, v] of Object.entries(existingEn)) {
  if (typeof v === 'string' && !valueToExistingKey.has(v)) {
    valueToExistingKey.set(v, k);
  }
}

const extractedKeys = fs.existsSync(EXTRACTED_FILE)
  ? JSON.parse(fs.readFileSync(EXTRACTED_FILE, 'utf8'))
  : {};

for (const [k, v] of Object.entries(extractedKeys)) {
  if (!valueToExistingKey.has(v)) valueToExistingKey.set(v, k);
}

function inferNamespace(relPath) {
  if (relPath.includes('/sales/pos')) return 'POS';
  if (relPath.includes('/sales')) return 'sales';
  if (relPath.includes('/purchases') || relPath.includes('/suppliers')) return 'purchases';
  if (relPath.includes('/products') || relPath.includes('/categories')) return 'products';
  if (relPath.includes('/inventory') || relPath.includes('/warehouses')) return 'inventory';
  if (relPath.includes('/finance') || relPath.includes('/payments')) return 'finance';
  if (relPath.includes('/accountant')) return 'accounting';
  if (relPath.includes('/tax')) return 'tax';
  if (relPath.includes('/payroll')) return 'payroll';
  if (relPath.includes('/hr') || relPath.includes('/staff')) return 'humanResources';
  if (relPath.includes('/crm') || relPath.includes('/customers')) return 'CRM';
  if (relPath.includes('/manufacturing')) return 'manufacturing';
  if (relPath.includes('/compliance') || relPath.includes('/audit-logs') || relPath.includes('/approvals')) return 'compliance';
  if (relPath.includes('/reports/ai') || relPath.includes('/assistant') || relPath.includes('/ai/') || relPath.includes('/chat/')) return 'intelligence';
  if (relPath.includes('/reports')) return 'reports';
  if (relPath.includes('/settings')) return 'settings';
  if (relPath.includes('/dashboard')) return 'dashboard';
  return 'common';
}

function toCamelKey(text, ns) {
  const words = text
    .replace(/['’]/g, '')
    .replace(/[^A-Za-z0-9]+/g, ' ')
    .trim()
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 5);
  if (words.length === 0) return 'label';
  let base = words
    .map((w, i) => (i === 0 ? w.toLowerCase() : w[0].toUpperCase() + w.slice(1).toLowerCase()))
    .join('');
  if (/^\d/.test(base)) base = 'k' + base;
  let candidate = `${ns}.${base}`;
  let idx = 2;
  while ((candidate in existingEn && existingEn[candidate] !== text) || (candidate in extractedKeys && extractedKeys[candidate] !== text)) {
    candidate = `${ns}.${base}${idx++}`;
  }
  return candidate;
}

function getOrCreateKey(text, ns) {
  const clean = text.replace(/\s+/g, ' ').trim();
  if (valueToExistingKey.has(clean)) return valueToExistingKey.get(clean);
  const key = toCamelKey(clean, ns);
  extractedKeys[key] = clean;
  valueToExistingKey.set(clean, key);
  return key;
}

function looksLikeUserEnglish(text) {
  if (!text) return false;
  const trimmed = text.replace(/\s+/g, ' ').trim();
  if (!trimmed || IGNORE_EXACT.has(trimmed)) return false;
  if (!/[A-Za-z]/.test(trimmed)) return false;
  if (/^(https?:\/\/|\/[a-z0-9/_-]+|#[0-9a-fA-F]{3,8}|[a-z0-9._-]+@[a-z0-9.-]+)$/.test(trimmed)) return false;
  if (/^[a-z0-9_.-]+$/.test(trimmed) && (trimmed.includes('_') || trimmed.includes('-') || trimmed.includes('.'))) return false;
  if (/^([a-z0-9:-]+\s+){2,}[a-z0-9:-]+$/.test(trimmed) && !/[A-Z]/.test(trimmed)) return false;
  const letters = trimmed.match(/[A-Za-z]/g);
  return Boolean(letters && letters.length >= 2);
}

function findEnclosingComponent(node) {
  let curr = node.parent;
  while (curr) {
    if (
      (ts.isFunctionDeclaration(curr) || ts.isFunctionExpression(curr) || ts.isArrowFunction(curr)) &&
      curr.body &&
      ts.isBlock(curr.body)
    ) {
      // Check if it's a React component (PascalCase name or default export or contains JSX)
      let name = '';
      if (curr.name && ts.isIdentifier(curr.name)) name = curr.name.text;
      else if (curr.parent && ts.isVariableDeclaration(curr.parent) && ts.isIdentifier(curr.parent.name)) {
        name = curr.parent.name.text;
      }
      const isComponentName = !name || /^[A-Z]/.test(name);
      if (isComponentName) {
        // Make sure it's top-level or exported, not an inline callback like .map(...)
        let p = curr.parent;
        const isCallback = ts.isCallExpression(p) || ts.isJsxExpression(p) || ts.isPropertyAssignment(p);
        if (!isCallback) return curr;
      }
    }
    curr = curr.parent;
  }
  return null;
}

function isInsideTranslationCall(node) {
  let curr = node.parent;
  while (curr) {
    if (ts.isCallExpression(curr)) {
      const exprText = curr.expression.getText ? curr.expression.getText() : '';
      if (/^(t|.*\.t|getDisplayLabel|getPageTitle|console\.(log|warn|error|debug))$/.test(exprText)) {
        return true;
      }
    }
    curr = curr.parent;
  }
  return false;
}

function processFile(filePath) {
  const rel = path.relative(ROOT, filePath).replace(/\\/g, '/');
  if (
    rel.startsWith('frontend/src/i18n/') ||
    rel.includes('__tests__/') ||
    rel.endsWith('.test.ts') ||
    rel.endsWith('.test.tsx') ||
    rel.endsWith('.spec.ts') ||
    rel.endsWith('.d.ts') ||
    !filePath.endsWith('.tsx')
  ) {
    return false;
  }

  let content = fs.readFileSync(filePath, 'utf8');
  const sf = ts.createSourceFile(filePath, content, ts.ScriptTarget.Latest, true, ts.ScriptKind.TSX);
  const ns = inferNamespace(rel);

  const edits = []; // { start, end, replacement }
  const componentNeeds = new Map(); // componentNode -> Set<'t' | 'formatDate'>

  function markNeed(comp, need) {
    if (!comp) return;
    if (!componentNeeds.has(comp)) componentNeeds.set(comp, new Set());
    componentNeeds.get(comp).add(need);
  }

  function visit(node) {
    if (ts.isJsxText(node)) {
      const raw = node.getText(sf);
      if (looksLikeUserEnglish(raw)) {
        const comp = findEnclosingComponent(node);
        if (comp) {
          const leading = /^\s/.test(raw) ? ' ' : '';
          const trailing = /\s$/.test(raw) ? ' ' : '';
          const key = getOrCreateKey(raw, ns);
          edits.push({ start: node.getStart(sf), end: node.getEnd(), replacement: `${leading}{t('${key}')}${trailing}` });
          markNeed(comp, 't');
          return;
        }
      }
    } else if (ts.isJsxAttribute(node)) {
      const attrName = node.name.getText(sf);
      if (USER_ATTRS.has(attrName) && node.initializer) {
        let litNode = null;
        if (ts.isStringLiteral(node.initializer)) litNode = node.initializer;
        else if (
          ts.isJsxExpression(node.initializer) &&
          node.initializer.expression &&
          (ts.isStringLiteral(node.initializer.expression) || ts.isNoSubstitutionTemplateLiteral(node.initializer.expression))
        ) {
          litNode = node.initializer.expression;
        }
        if (litNode && looksLikeUserEnglish(litNode.text)) {
          const comp = findEnclosingComponent(node);
          if (comp) {
            const key = getOrCreateKey(litNode.text, ns);
            const start = ts.isJsxExpression(node.initializer) ? node.initializer.getStart(sf) : litNode.getStart(sf);
            const end = ts.isJsxExpression(node.initializer) ? node.initializer.getEnd() : litNode.getEnd();
            edits.push({ start, end, replacement: `{t('${key}')}` });
            markNeed(comp, 't');
            return;
          }
        }
      }
    } else if (ts.isJsxExpression(node) && node.expression && ts.isJsxElement(node.parent)) {
      if (ts.isStringLiteral(node.expression) || ts.isNoSubstitutionTemplateLiteral(node.expression)) {
        if (looksLikeUserEnglish(node.expression.text)) {
          const comp = findEnclosingComponent(node);
          if (comp) {
            const key = getOrCreateKey(node.expression.text, ns);
            edits.push({ start: node.getStart(sf), end: node.getEnd(), replacement: `{t('${key}')}` });
            markNeed(comp, 't');
            return;
          }
        }
      }
    } else if (ts.isPropertyAssignment(node)) {
      const propName = ts.isIdentifier(node.name) ? node.name.text : ts.isStringLiteral(node.name) ? node.name.text : '';
      if (
        USER_PROPS.has(propName) &&
        (ts.isStringLiteral(node.initializer) || ts.isNoSubstitutionTemplateLiteral(node.initializer)) &&
        !isInsideTranslationCall(node)
      ) {
        const val = node.initializer.text;
        if (looksLikeUserEnglish(val) && (/\s/.test(val) || /^[A-Z]/.test(val))) {
          const comp = findEnclosingComponent(node);
          if (comp) {
            const key = getOrCreateKey(val, ns);
            edits.push({ start: node.initializer.getStart(sf), end: node.initializer.getEnd(), replacement: `t('${key}')` });
            markNeed(comp, 't');
            return;
          }
        }
      }
    } else if (ts.isCallExpression(node)) {
      const exprText = node.expression.getText(sf);
      if (/^(toast\.(success|error|info|warning)|showToast)$/.test(exprText) && node.arguments.length >= 1) {
        const arg = node.arguments[0];
        if ((ts.isStringLiteral(arg) || ts.isNoSubstitutionTemplateLiteral(arg)) && looksLikeUserEnglish(arg.text)) {
          const comp = findEnclosingComponent(node);
          if (comp) {
            const key = getOrCreateKey(arg.text, ns);
            edits.push({ start: arg.getStart(sf), end: arg.getEnd(), replacement: `t('${key}')` });
            markNeed(comp, 't');
            return;
          }
        }
      }
      if (
        (exprText.endsWith('.toLocaleDateString') || exprText.endsWith('.toLocaleString')) &&
        ts.isPropertyAccessExpression(node.expression) &&
        ts.isNewExpression(node.expression.expression) &&
        node.expression.expression.expression.getText(sf) === 'Date' &&
        node.expression.expression.arguments &&
        node.expression.expression.arguments.length === 1 &&
        (node.arguments.length === 0 || (ts.isStringLiteral(node.arguments[0]) && node.arguments[0].text.startsWith('en')))
      ) {
        const comp = findEnclosingComponent(node);
        if (comp) {
          const dateArg = node.expression.expression.arguments[0].getText(sf);
          const isDateTime = exprText.endsWith('.toLocaleString');
          const repl = isDateTime
            ? `formatDate(${dateArg}, { dateStyle: 'medium', timeStyle: 'short' })`
            : `formatDate(${dateArg})`;
          edits.push({ start: node.getStart(sf), end: node.getEnd(), replacement: repl });
          markNeed(comp, 'formatDate');
          return;
        }
      }
    }

    ts.forEachChild(node, visit);
  }

  visit(sf);
  if (edits.length === 0) return false;

  // Add useLocale() destructuring inside components that need it
  for (const [comp, needs] of componentNeeds.entries()) {
    const bodyText = comp.body.getText(sf);
    const hasUseLocaleCall = /useLocale\(\)/.test(bodyText);
    if (!hasUseLocaleCall) {
      const want = [...needs].join(', ');
      const insertPos = comp.body.getStart(sf) + 1; // right after '{'
      edits.push({ start: insertPos, end: insertPos, replacement: `\n  const { ${want} } = useLocale();` });
    } else {
      // Ensure needed identifiers are destructured if useLocale() is already called
      const m = bodyText.match(/const\s*\{([^}]+)\}\s*=\s*useLocale\(\)/);
      if (m) {
        const existing = m[1].split(',').map(s => s.trim()).filter(Boolean);
        const missing = [...needs].filter(n => !existing.some(e => e === n || e.endsWith(`: ${n}`)));
        if (missing.length > 0) {
          const matchIdx = comp.body.getStart(sf) + m.index;
          const braceEnd = matchIdx + m[0].indexOf('}');
          edits.push({ start: braceEnd, end: braceEnd, replacement: `, ${missing.join(', ')}` });
        }
      }
    }
  }

  // Ensure import { useLocale } from '@/i18n';
  if (!/from\s+['"]@\/i18n['"]/.test(content)) {
    let insertImportPos = 0;
    const useClientMatch = content.match(/^['"]use client['"];?\r?\n/);
    if (useClientMatch) insertImportPos = useClientMatch[0].length;
    edits.push({ start: insertImportPos, end: insertImportPos, replacement: `import { useLocale } from '@/i18n';\n` });
  } else if (!/\buseLocale\b/.test(content)) {
    const m = content.match(/import\s*\{([^}]+)\}\s*from\s*['"]@\/i18n['"]/);
    if (m) {
      const braceEnd = m.index + m[0].indexOf('}');
      edits.push({ start: braceEnd, end: braceEnd, replacement: `, useLocale` });
    }
  }

  // Apply edits in reverse order
  edits.sort((a, b) => b.start - a.start || b.end - a.end);
  for (const e of edits) {
    content = content.slice(0, e.start) + e.replacement + content.slice(e.end);
  }
  fs.writeFileSync(filePath, content, 'utf8');
  return true;
}

function walk(dir) {
  const out = [];
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      if (entry.name === 'node_modules' || entry.name.startsWith('.next')) continue;
      out.push(...walk(full));
    } else if (entry.name.endsWith('.tsx')) {
      out.push(full);
    }
  }
  return out;
}

const files = walk(FRONTEND_SRC);
let changed = 0;
for (const f of files) {
  if (processFile(f)) changed++;
}
fs.writeFileSync(EXTRACTED_FILE, JSON.stringify(extractedKeys, null, 2), 'utf8');
console.log(`Updated ${changed} files. Total extracted keys in scripts/extracted-keys.json: ${Object.keys(extractedKeys).length}`);
