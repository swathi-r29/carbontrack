/**
 * Locale and text-direction helpers for CarbonTrack's 9 supported languages.
 * Kept React-free so unit tests and i18n bootstrap can import it directly.
 */

export const SUPPORTED_LANGUAGES = Object.freeze([
  'en', 'ta', 'hi', 'es', 'fr', 'de', 'ar', 'zh', 'ja',
]);

export const RTL_LANGUAGES = new Set(['ar']);

const INTL_LOCALES = {
  en: 'en-GB',
  ta: 'ta-IN',
  hi: 'hi-IN',
  es: 'es-ES',
  fr: 'fr-FR',
  de: 'de-DE',
  // Arabic script for month/weekday names with Western digits so scientific kg CO2e values stay aligned.
  ar: 'ar-u-nu-latn',
  zh: 'zh-CN',
  ja: 'ja-JP',
};

/**
 * Normalise a BCP-47 language tag (e.g. "ar-SA", "ta_IN", "en,hi;q=0.8") to a supported base code.
 */
export function normalizeLanguage(raw) {
  if (typeof raw !== 'string' || !raw.trim()) return 'en';
  const primary = raw.split(',')[0].split(';')[0].trim().toLowerCase();
  const base = primary.split(/[-_]/)[0];
  return SUPPORTED_LANGUAGES.includes(base) ? base : 'en';
}

export function isRtlLanguage(raw) {
  return RTL_LANGUAGES.has(normalizeLanguage(raw));
}

export function getTextDirection(raw) {
  return isRtlLanguage(raw) ? 'rtl' : 'ltr';
}

export function getIntlLocale(raw) {
  return INTL_LOCALES[normalizeLanguage(raw)] || 'en-GB';
}

export function getActiveDocumentLanguage() {
  if (typeof document !== 'undefined' && document.documentElement?.lang) {
    return normalizeLanguage(document.documentElement.lang);
  }
  return 'en';
}

/**
 * Synchronise <html lang="..." dir="..."> with the active i18next language.
 */
export function applyDocumentLanguage(raw) {
  const lang = normalizeLanguage(raw);
  const dir = getTextDirection(lang);
  if (typeof document !== 'undefined' && document.documentElement) {
    document.documentElement.lang = lang;
    document.documentElement.dir = dir;
  }
  return { lang, dir };
}
