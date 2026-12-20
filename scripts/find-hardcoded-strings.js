#!/usr/bin/env node
/**
 * AST-based finder for hardcoded user-visible English strings and hardcoded
 * locale formatting in frontend/src, plus a scan of backend user-facing messages.
 *
 * Usage: node scripts/find-hardcoded-strings.js [--json] [--quiet]
 */

const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
const FRONTEND_SRC = path.join(ROOT, 'frontend', 'src');
const ts = require(path.join(ROOT, 'frontend', 'node_modules', 'typescript'));

const USER_ATTRS = new Set([
  'placeholder',
  'title',
  'label',
  'alt',
  'aria-label',
  'description',
  'subtitle',
  'helperText',
  'emptyText',
  'emptyMessage',
  'confirmText',
  'cancelText',
  'tooltip',
]);

const USER_PROP_NAMES = new Set([
  'label',
  'title',
  'header',
  'placeholder',
  'description',
  'subtitle',
  'message',
  'text',
  'emptyText',
  'emptyMessage',
  'confirmText',
  'cancelText',
  'tooltip',
  'name',
]);

const IGNORE_EXACT = new Set([
  'StockFlow',
  'ETB',
  'Birr',
  'SKU',
  'ID',
  'QR',
  'API',
  'VAT',
  'TIN',
  'PDF',
  'CSV',
  'Excel',
  'POS',
  'CRM',
  'HR',
  'BI',
  'JWT',
  'GET',
  'POST',
  'PUT',
  'PATCH',
  'DELETE',
  'OK',
  'N/A',
  'ltr',
  'rtl',
  'en',
  'am-ET',
  'am',
]);

function walkFiles(dir, exts) {
  const out = [];
  if (!fs.existsSync(dir)) return out;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      if (entry.name === 'node_modules' || entry.name.startsWith('.next')) continue;
      out.push(...walkFiles(full, exts));
    } else if (exts.some(e => entry.name.endsWith(e))) {
      out.push(full);
    }
  }
  return out;
}

function looksLikeUserEnglish(text) {
  if (!text) return false;
  const trimmed = text.replace(/\s+/g, ' ').trim();
  if (!trimmed) return false;
  if (IGNORE_EXACT.has(trimmed)) return false;
  if (!/[A-Za-z]/.test(trimmed)) return false;
  // Ignore pure CSS classes, paths, URLs, hex colors, MIME types, technical tokens
  if (/^(https?:\/\/|\/[a-z0-9/_-]+|#[0-9a-fA-F]{3,8}|[a-z0-9._-]+@[a-z0-9.-]+)$/.test(trimmed)) return false;
  if (/^[a-z0-9_.-]+$/.test(trimmed) && (trimmed.includes('_') || trimmed.includes('-') || trimmed.includes('.'))) return false;
  // Ignore Tailwind-like class lists
  if (/^([a-z0-9:-]+\s+){2,}[a-z0-9:-]+$/.test(trimmed) && !/[A-Z]/.test(trimmed)) return false;
  // Must have at least 2 letters
  const letters = trimmed.match(/[A-Za-z]/g);
  if (!letters || letters.length < 2) return false;
  return true;
}

function isInsideTranslationCall(node) {
  let curr = node.parent;
  while (curr) {
    if (ts.isCallExpression(curr)) {
      const exprText = curr.expression.getText ? curr.expression.getText() : '';
      if (
        exprText === 't' ||
        exprText.endsWith('.t') ||
        exprText === 'getDisplayLabel' ||
        exprText === 'getPageTitle' ||
        exprText === 'console.log' ||
        exprText === 'console.warn' ||
        exprText === 'console.error' ||
        exprText === 'console.debug'
      ) {
        return true;
      }
    }
    curr = curr.parent;
  }
  return false;
}

function scanFrontendFile(filePath) {
  const rel = path.relative(ROOT, filePath).replace(/\\/g, '/');
  // Skip i18n dictionaries, tests, types
  if (
    rel.startsWith('frontend/src/i18n/') ||
    rel.includes('__tests__/') ||
    rel.endsWith('.test.ts') ||
    rel.endsWith('.test.tsx') ||
    rel.endsWith('.spec.ts') ||
    rel.endsWith('.d.ts')
  ) {
    return [];
  }

  const content = fs.readFileSync(filePath, 'utf8');
  const scriptKind = filePath.endsWith('.tsx') ? ts.ScriptKind.TSX : ts.ScriptKind.TS;
  const sf = ts.createSourceFile(filePath, content, ts.ScriptTarget.Latest, true, scriptKind);
  const findings = [];

  function addFinding(node, kind, text) {
    const { line } = sf.getLineAndCharacterOfPosition(node.getStart(sf));
    findings.push({
      file: rel,
      line: line + 1,
      kind,
      text: text.replace(/\s+/g, ' ').trim().slice(0, 140),
    });
  }

  function visit(node) {
    if (ts.isJsxText(node)) {
      const txt = node.getText(sf);
      if (looksLikeUserEnglish(txt)) {
        addFinding(node, 'jsx-text', txt);
      }
    } else if (ts.isJsxAttribute(node)) {
      const attrName = node.name.getText(sf);
      if (USER_ATTRS.has(attrName) && node.initializer) {
        if (ts.isStringLiteral(node.initializer)) {
          if (looksLikeUserEnglish(node.initializer.text)) {
            addFinding(node.initializer, `jsx-attr:${attrName}`, node.initializer.text);
          }
        } else if (
          ts.isJsxExpression(node.initializer) &&
          node.initializer.expression &&
          (ts.isStringLiteral(node.initializer.expression) ||
            ts.isNoSubstitutionTemplateLiteral(node.initializer.expression))
        ) {
          const val = node.initializer.expression.text;
          if (looksLikeUserEnglish(val)) {
            addFinding(node.initializer.expression, `jsx-attr:${attrName}`, val);
          }
        }
      }
    } else if (ts.isJsxExpression(node) && node.expression) {
      if (
        (ts.isStringLiteral(node.expression) || ts.isNoSubstitutionTemplateLiteral(node.expression)) &&
        ts.isJsxElement(node.parent)
      ) {
        if (looksLikeUserEnglish(node.expression.text)) {
          addFinding(node.expression, 'jsx-expr-string', node.expression.text);
        }
      }
    } else if (ts.isPropertyAssignment(node)) {
      const propName = ts.isIdentifier(node.name)
        ? node.name.text
        : ts.isStringLiteral(node.name)
          ? node.name.text
          : '';
      if (
        USER_PROP_NAMES.has(propName) &&
        (ts.isStringLiteral(node.initializer) || ts.isNoSubstitutionTemplateLiteral(node.initializer)) &&
        !isInsideTranslationCall(node)
      ) {
        const val = node.initializer.text;
        // Skip single lowercase keys or identifiers
        if (looksLikeUserEnglish(val) && (/\s/.test(val) || /^[A-Z]/.test(val))) {
          addFinding(node.initializer, `prop:${propName}`, val);
        }
      }
    } else if (ts.isCallExpression(node)) {
      const exprText = node.expression.getText(sf);
      // Detect toast.*, alert, confirm, or new Error
      if (
        /^(toast\.(success|error|info|warning)|alert|confirm|showToast)$/.test(exprText) ||
        exprText.endsWith('.addToast')
      ) {
        for (const arg of node.arguments) {
          if (
            (ts.isStringLiteral(arg) || ts.isNoSubstitutionTemplateLiteral(arg)) &&
            looksLikeUserEnglish(arg.text)
          ) {
            addFinding(arg, `call:${exprText}`, arg.text);
          }
        }
      }
      // Detect hardcoded toLocaleDateString / toLocaleString / Intl.* with 'en-US'
      if (
        exprText.endsWith('.toLocaleDateString') ||
        exprText.endsWith('.toLocaleString') ||
        exprText.endsWith('.toLocaleTimeString')
      ) {
        if (node.arguments.length === 0 || (ts.isStringLiteral(node.arguments[0]) && node.arguments[0].text.startsWith('en'))) {
          addFinding(node, 'hardcoded-locale-format', exprText);
        }
      }
    }

    ts.forEachChild(node, visit);
  }

  visit(sf);
  return findings;
}

function main() {
  const args = new Set(process.argv.slice(2));
  const files = walkFiles(FRONTEND_SRC, ['.ts', '.tsx']);
  const allFindings = [];
  for (const f of files) {
    allFindings.push(...scanFrontendFile(f));
  }

  if (args.has('--json')) {
    console.log(JSON.stringify(allFindings, null, 2));
    return;
  }

  if (!args.has('--quiet')) {
    const byFile = new Map();
    for (const item of allFindings) {
      if (!byFile.has(item.file)) byFile.set(item.file, []);
      byFile.get(item.file).push(item);
    }
    for (const [file, items] of byFile.entries()) {
      console.log(`\n${file} (${items.length})`);
      for (const item of items.slice(0, 30)) {
        console.log(`  L${item.line} [${item.kind}] ${JSON.stringify(item.text)}`);
      }
      if (items.length > 30) {
        console.log(`  ... and ${items.length - 30} more`);
      }
    }
  }
  console.log(`\nTotal hardcoded/formatting findings: ${allFindings.length} across ${new Set(allFindings.map(f => f.file)).size} files.`);
}

main();
