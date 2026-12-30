import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

import {
  SUPPORTED_LANGUAGES,
  normalizeLanguage,
  isRtlLanguage,
  getTextDirection,
  getIntlLocale,
  applyDocumentLanguage,
} from '../src/utils/localeHelpers.js';
import { formatDate, formatNumber } from '../src/utils/formatters.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, '..', '..');

test('localeHelpers normalises language tags and detects Arabic RTL accurately', () => {
  assert.deepEqual([...SUPPORTED_LANGUAGES], ['en', 'ta', 'hi', 'es', 'fr', 'de', 'ar', 'zh', 'ja']);

  assert.equal(normalizeLanguage('ar-SA'), 'ar');
  assert.equal(normalizeLanguage('ar,en;q=0.8'), 'ar');
  assert.equal(normalizeLanguage('ta_IN'), 'ta');
  assert.equal(normalizeLanguage('hi-IN'), 'hi');
  assert.equal(normalizeLanguage('xx-YY'), 'en');
  assert.equal(normalizeLanguage(''), 'en');
  assert.equal(normalizeLanguage(null), 'en');

  assert.equal(isRtlLanguage('ar'), true);
  assert.equal(isRtlLanguage('ar-EG'), true);
  assert.equal(isRtlLanguage('en'), false);
  assert.equal(isRtlLanguage('ta'), false);
  assert.equal(isRtlLanguage('hi'), false);

  assert.equal(getTextDirection('ar'), 'rtl');
  assert.equal(getTextDirection('en'), 'ltr');
  assert.equal(getTextDirection('ta'), 'ltr');
});

test('applyDocumentLanguage updates documentElement lang and dir for RTL and LTR', () => {
  const prevDoc = globalThis.document;
  globalThis.document = { documentElement: { lang: 'en', dir: 'ltr' } };
  try {
    assert.deepEqual(applyDocumentLanguage('ar-SA'), { lang: 'ar', dir: 'rtl' });
    assert.equal(globalThis.document.documentElement.lang, 'ar');
    assert.equal(globalThis.document.documentElement.dir, 'rtl');

    assert.deepEqual(applyDocumentLanguage('ta-IN'), { lang: 'ta', dir: 'ltr' });
    assert.equal(globalThis.document.documentElement.lang, 'ta');
    assert.equal(globalThis.document.documentElement.dir, 'ltr');

    assert.deepEqual(applyDocumentLanguage('unknown'), { lang: 'en', dir: 'ltr' });
    assert.equal(globalThis.document.documentElement.lang, 'en');
    assert.equal(globalThis.document.documentElement.dir, 'ltr');
  } finally {
    globalThis.document = prevDoc;
  }
});

test('formatDate and formatNumber respect active locale and keep Western digits for Arabic', () => {
  assert.equal(getIntlLocale('ar'), 'ar-u-nu-latn');
  assert.equal(getIntlLocale('en'), 'en-GB');
  assert.equal(getIntlLocale('ta'), 'ta-IN');

  const arNum = formatNumber(1234.5, 1, 'ar');
  assert.match(arNum, /1.*234.*5/);
  assert.equal(formatNumber(1234.5, 1, 'en'), '1,234.5');

  const arDate = formatDate('2026-06-15T12:00:00Z', {}, 'ar');
  assert.match(arDate, /2026/);
  assert.match(arDate, /15/);
  assert.equal(formatDate('2026-06-15T12:00:00Z', {}, 'en'), '15 Jun 2026');
});

test('i18n.js passes duplicate-key and empty-value check with zero violations', () => {
  const output = execFileSync(process.execPath, [path.join(repoRoot, 'scripts', 'check-i18n.mjs')], {
    encoding: 'utf8',
  });
  assert.match(output, /i18n duplicate keys found: 0/);
  assert.match(output, /i18n empty translation values found: 0/);
});

test('i18n.js retains previously shadowed keys and matches EmailLocalizer languages', () => {
  const i18nSource = fs.readFileSync(path.join(repoRoot, 'frontend', 'src', 'i18n.js'), 'utf8');
  const start = i18nSource.indexOf('{', i18nSource.indexOf('const resources = '));
  let depth = 0;
  let end = -1;
  for (let i = start; i < i18nSource.length; i++) {
    const ch = i18nSource[i];
    if (ch === "'" || ch === '"' || ch === '`') {
      const q = ch;
      i++;
      while (i < i18nSource.length) {
        if (i18nSource[i] === '\\') { i += 2; continue; }
        if (i18nSource[i] === q) break;
        i++;
      }
      continue;
    }
    if (ch === '{') depth++;
    else if (ch === '}') {
      depth--;
      if (depth === 0) { end = i; break; }
    }
  }
  const resources = new Function(`return (${i18nSource.slice(start, end + 1)});`)();

  // Check restored shadowed keys exist (previously overwritten by duplicate blocks).
  assert.equal(resources.en.translation.settingsPage.organization, 'Organization');
  assert.ok(resources.en.translation.orgPortal.departmentComparison);
  assert.ok(resources.en.translation.offsetPage.netZeroTitle);
  assert.ok(resources.ta.translation.common.status?.active);
  assert.ok(resources.ta.translation.goals.titles?.['Cut Electricity Use']);
  assert.ok(resources.hi.translation.settingsPage.organization);

  // Check fallback configuration prevents blank strings.
  assert.match(i18nSource, /fallbackLng:\s*'en'/);
  assert.match(i18nSource, /returnEmptyString:\s*false/);
  assert.match(i18nSource, /returnNull:\s*false/);
  assert.match(i18nSource, /applyDocumentLanguage\(/);

  // Check ta and hi have 0 missing keys compared to en.
  const flatKeys = (obj, prefix = '', out = new Set()) => {
    for (const [k, v] of Object.entries(obj)) {
      const nk = prefix ? `${prefix}.${k}` : k;
      if (v && typeof v === 'object' && !Array.isArray(v)) flatKeys(v, nk, out);
      else out.add(nk);
    }
    return out;
  };
  const enKeys = flatKeys(resources.en.translation);
  for (const fullLang of ['ta', 'hi']) {
    const langKeys = flatKeys(resources[fullLang].translation);
    const missing = [...enKeys].filter((k) => !langKeys.has(k));
    assert.deepEqual(missing, [], `Expected 0 missing keys for ${fullLang}, found: ${missing.join(', ')}`);
  }

  // Check backend EmailLocalizer supports the exact same 9 language codes.
  const emailLocalizer = fs.readFileSync(
    path.join(repoRoot, 'backend', 'src', 'main', 'java', 'com', 'carbontrack', 'backend', 'service', 'EmailLocalizer.java'),
    'utf8'
  );
  for (const lang of SUPPORTED_LANGUAGES) {
    assert.ok(resources[lang]?.translation, `Missing frontend resources for ${lang}`);
    assert.match(emailLocalizer, new RegExp(`"${lang}"`), `Missing EmailLocalizer entry for ${lang}`);
  }
});
