#!/usr/bin/env node
/**
 * check-i18n.mjs
 * Zero-dependency audit & CI check for frontend/src/i18n.js:
 *  - Detects duplicate object keys at any nesting level (including exact lines)
 *  - Reports translation key coverage across all 9 supported languages vs. `en`
 *
 * Flags:
 *   --report   Print full coverage & duplicate report (exit 0 unless parse fails)
 *   (default)  Fail with exit code 1 if ANY duplicate key exists
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, '..');
const i18nPath = path.join(repoRoot, 'frontend', 'src', 'i18n.js');
const reportOnly = process.argv.includes('--report');
const showMissing = process.argv.includes('--missing');

const src = fs.readFileSync(i18nPath, 'utf8');

function lineOf(index) {
  let line = 1;
  for (let i = 0; i < index; i++) {
    if (src.charCodeAt(i) === 10) line++;
  }
  return line;
}

// Extract the `const resources = { ... };` object literal slice
const startMarker = 'const resources = ';
const startIdx = src.indexOf(startMarker);
if (startIdx === -1) {
  console.error('Could not locate `const resources =` in frontend/src/i18n.js');
  process.exit(1);
}

const objStart = src.indexOf('{', startIdx);

// Scan tokens inside resources object tracking nested objects, duplicate keys, and empty values
const duplicates = [];
const emptyValues = [];
const allKeysByLang = {};
const stack = []; // { path: string[], seen: Map<string, number>, expectKey: boolean }

function skipWhitespaceAndComments(i) {
  while (i < src.length) {
    const ch = src[i];
    const next = src[i + 1];
    if (ch === ' ' || ch === '\t' || ch === '\r' || ch === '\n') {
      i++;
    } else if (ch === '/' && next === '/') {
      i += 2;
      while (i < src.length && src[i] !== '\n') i++;
    } else if (ch === '/' && next === '*') {
      i += 2;
      while (i < src.length && !(src[i] === '*' && src[i + 1] === '/')) i++;
      i += 2;
    } else {
      break;
    }
  }
  return i;
}

function readString(i) {
  const quote = src[i++];
  let value = '';
  while (i < src.length) {
    const ch = src[i++];
    if (ch === '\\') {
      value += src[i++] ?? '';
    } else if (ch === quote) {
      return { value, next: i };
    } else {
      value += ch;
    }
  }
  throw new Error('Unterminated string literal at line ' + lineOf(i));
}

function readIdentifier(i) {
  const start = i;
  while (i < src.length && /[A-Za-z0-9_$]/.test(src[i])) i++;
  return { value: src.slice(start, i), next: i };
}

let i = objStart;
let pendingKey = null;

while (i < src.length) {
  i = skipWhitespaceAndComments(i);
  if (i >= src.length) break;
  const ch = src[i];

  if (ch === '{') {
    const parent = stack[stack.length - 1];
    const newPath = parent && pendingKey != null ? [...parent.path, pendingKey] : [];
    stack.push({ path: newPath, seen: new Map(), expectKey: true });
    pendingKey = null;
    i++;
    continue;
  }

  if (ch === '}') {
    stack.pop();
    pendingKey = null;
    i++;
    if (stack.length === 0) break;
    continue;
  }

  if (ch === '[') {
    // Skip arrays while preserving strings/comments inside arrays
    let depth = 1;
    i++;
    while (i < src.length && depth > 0) {
      i = skipWhitespaceAndComments(i);
      const ac = src[i];
      if (ac === "'" || ac === '"' || ac === '`') {
        i = readString(i).next;
      } else if (ac === '[') {
        depth++;
        i++;
      } else if (ac === ']') {
        depth--;
        i++;
      } else {
        i++;
      }
    }
    pendingKey = null;
    continue;
  }

  const top = stack[stack.length - 1];
  if (!top) {
    i++;
    continue;
  }

  if (ch === ',') {
    top.expectKey = true;
    pendingKey = null;
    i++;
    continue;
  }

  if (ch === ':') {
    top.expectKey = false;
    i++;
    continue;
  }

  if (top.expectKey) {
    let keyRes = null;
    const keyStart = i;
    if (ch === "'" || ch === '"') {
      keyRes = readString(i);
    } else if (/[A-Za-z_$]/.test(ch)) {
      keyRes = readIdentifier(i);
    } else {
      i++;
      continue;
    }

    const afterKey = skipWhitespaceAndComments(keyRes.next);
    if (src[afterKey] === ':') {
      const line = lineOf(keyStart);
      const fullPath = [...top.path, keyRes.value].join('.');
      if (top.seen.has(keyRes.value)) {
        duplicates.push({
          path: fullPath,
          firstLine: top.seen.get(keyRes.value),
          duplicateLine: line,
        });
      } else {
        top.seen.set(keyRes.value, line);
      }
      pendingKey = keyRes.value;
      top.expectKey = false;
      i = afterKey + 1;
      continue;
    }
    i = keyRes.next;
    continue;
  }

  // Value token
  if (ch === "'" || ch === '"' || ch === '`') {
    const valRes = readString(i);
    if (pendingKey != null) {
      const fullParts = [...top.path, pendingKey];
      // Expected shape: <lang>.translation.<key...>
      if (fullParts[1] === 'translation' && fullParts.length >= 3) {
        const lang = fullParts[0];
        const keyPath = fullParts.slice(2).join('.');
        if (!allKeysByLang[lang]) allKeysByLang[lang] = new Set();
        allKeysByLang[lang].add(keyPath);
        if (valRes.value.trim() === '') {
          emptyValues.push({ path: fullParts.join('.'), line: lineOf(i) });
        }
      }
    }
    pendingKey = null;
    i = valRes.next;
    continue;
  }

  i++;
}

const langs = ['en', 'ta', 'hi', 'es', 'fr', 'de', 'ar', 'zh', 'ja'];
const enKeys = allKeysByLang.en || new Set();

console.log(`i18n duplicate keys found: ${duplicates.length}`);
if (duplicates.length > 0) {
  for (const d of duplicates) {
    console.log(`  DUP ${d.path} (first line ${d.firstLine}, duplicate line ${d.duplicateLine})`);
  }
}

console.log(`i18n empty translation values found: ${emptyValues.length}`);
if (emptyValues.length > 0) {
  for (const e of emptyValues) {
    console.log(`  EMPTY ${e.path} (line ${e.line})`);
  }
}

console.log(`\nKey coverage vs. en (${enKeys.size} keys):`);
for (const lang of langs) {
  const langKeys = allKeysByLang[lang] || new Set();
  const missing = [...enKeys].filter((k) => !langKeys.has(k));
  const pct = enKeys.size > 0 ? ((langKeys.size / enKeys.size) * 100).toFixed(1) : '0.0';
  console.log(`  ${lang}: ${langKeys.size}/${enKeys.size} (${pct}%) — ${missing.length} missing`);
  if (showMissing && missing.length > 0) {
    console.log(`    sample: ${missing.slice(0, 10).join(', ')}`);
  }
}

if (!reportOnly && (duplicates.length > 0 || emptyValues.length > 0)) {
  process.exit(1);
}
