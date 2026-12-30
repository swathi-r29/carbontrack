/**
 * recommendationHelpers.js
 * ─────────────────────────────────────────────────────────────────────────────
 * Shared recommendation formatting, deduplication, and localisation helpers.
 *
 * Key invariant: valid live Gemini tips (`source === 'GEMINI'`) are NEVER
 * overwritten by static i18n copy. Static translations are used strictly as
 * fallbacks when Gemini is unavailable, timed out, empty, or history is empty.
 */

export function resolveTipKey(activityType) {
  const type = String(activityType || '').toLowerCase();
  if (type.includes('petrol')) return 'petrol';
  if (type.includes('diesel')) return 'diesel';
  if (type.includes('transit') || type.includes('bus') || type.includes('train') || type.includes('subway') || type.includes('metro')) {
    return 'transit';
  }
  if (type.includes('flight') || type.includes('plane')) return 'general';
  if (type.includes('bike') || type.includes('cycle') || type.includes('walk')) return 'transit';
  if (type.includes('electricity') || type.includes('energy') || type.includes('grid') || type.includes('solar') || type.includes('wind') || type.includes('gas') || type.includes('lpg') || type.includes('coal') || type.includes('heating')) {
    return 'energy';
  }
  if (type.includes('meat') || type.includes('beef') || type.includes('food') || type.includes('diet') || type.includes('lamb') || type.includes('mutton') || type.includes('pork') || type.includes('chicken') || type.includes('fish') || type.includes('dairy') || type.includes('egg') || type.includes('coffee') || type.includes('vegetable') || type.includes('fruit')) {
    return 'food';
  }
  if (type.includes('shopping') || type.includes('clothing') || type.includes('furniture') || type.includes('smartphone') || type.includes('laptop') || type.includes('tv') || type.includes('electronics') || type.includes('books')) {
    return 'shopping';
  }
  return 'general';
}

export function getLocalizedTip(item, t) {
  if (!item) return '';
  const serverTip = typeof item.tip === 'string' ? item.tip.trim() : '';
  const source = String(item.source || '').toUpperCase();

  // Never overwrite a valid live Gemini-generated tip with static translations.
  if (source === 'GEMINI' && serverTip) {
    return serverTip;
  }

  // Legacy response without explicit source field: preserve non-blank tip text.
  if (!source && serverTip) {
    return serverTip;
  }

  const tipKey = resolveTipKey(item.activityType);
  const translationKey = source === 'EMPTY_HISTORY'
    ? 'recommendationsPage.emptyHistoryTip'
    : `recommendationsPage.activityTips.${tipKey}`;
  const localized = t ? t(translationKey, { defaultValue: '' }) : '';
  if (localized && localized !== translationKey) {
    return localized;
  }

  return serverTip;
}

export function getRecommendationMeta(activityType, t) {
  const type = String(activityType || '').toLowerCase();
  if (type.includes('bus') || type.includes('train') || type.includes('transit') || type.includes('subway') || type.includes('metro')) {
    return {
      icon: '🚌',
      category: 'transport',
      title: t('recommendationsPage.titles.publicTransit'),
    };
  }
  if (type.includes('car') || type.includes('transport') || type.includes('taxi') || type.includes('motorcycle') || type.includes('flight') || type.includes('petrol') || type.includes('diesel')) {
    return {
      icon: type.includes('flight') ? '✈️' : '🚗',
      category: 'transport',
      title: t('recommendationsPage.titles.transport'),
    };
  }
  if (type.includes('beef') || type.includes('meat') || type.includes('food') || type.includes('lamb') || type.includes('mutton') || type.includes('pork') || type.includes('chicken') || type.includes('fish') || type.includes('dairy') || type.includes('egg') || type.includes('coffee') || type.includes('vegetable') || type.includes('fruit')) {
    return {
      icon: '🍔',
      category: 'food',
      title: t('recommendationsPage.titles.diet'),
    };
  }
  if (type.includes('energy') || type.includes('electricity') || type.includes('grid') || type.includes('solar') || type.includes('wind') || type.includes('gas') || type.includes('lpg') || type.includes('coal') || type.includes('heating')) {
    return {
      icon: '⚡',
      category: 'energy',
      title: t('recommendationsPage.titles.energy'),
    };
  }
  if (type.includes('furniture')) {
    return {
      icon: '🛋️',
      category: 'home',
      title: t('recommendationsPage.titles.home'),
    };
  }
  if (type.includes('clothing') || type.includes('shopping') || type.includes('smartphone') || type.includes('laptop') || type.includes('tv') || type.includes('electronics') || type.includes('books')) {
    return {
      icon: '🛍️',
      category: 'shopping',
      title: t('recommendationsPage.titles.shopping'),
    };
  }
  return {
    icon: '💡',
    category: 'default',
    title: t('recommendationsPage.titles.eco'),
  };
}

/**
 * Deduplicate recommendation entries by normalized activityType and non-blank tip.
 */
export function dedupeRecommendations(items) {
  if (!Array.isArray(items)) return [];
  const seenTypes = new Set();
  const seenTips = new Set();
  const out = [];

  for (const item of items) {
    if (!item) continue;
    const typeKey = String(item.activityType || '').trim().toLowerCase();
    const tipKey = typeof item.tip === 'string' ? item.tip.trim().toLowerCase() : '';
    if (typeKey && seenTypes.has(typeKey)) continue;
    if (tipKey && seenTips.has(tipKey)) continue;
    if (typeKey) seenTypes.add(typeKey);
    if (tipKey) seenTips.add(tipKey);
    out.push(item);
  }
  return out;
}
