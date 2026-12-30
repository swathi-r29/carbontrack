/**
 * emissionFactorHelpers.js
 * ─────────────────────────────────────────────────────────────────────────────
 * Pure emission-factor lookup helpers aligned with backend
 * EmissionFactorResolver. Never returns a silent default (e.g. 1.0) or invents
 * factors when the backend catalog has no matching row.
 */

export const KM_PER_MILE = 1.609344;

const UNIT_ALIASES = {
  km: ['km'],
  mile: ['miles'],
  miles: ['miles', 'mile'],
  kwh: ['kwh'],
  l: ['litres', 'liters', 'l'],
  liter: ['litres', 'liters', 'l'],
  liters: ['litres', 'l'],
  litre: ['litres', 'liters', 'l'],
  litres: ['liters', 'l'],
  serving: ['servings', 'serving'],
  servings: ['serving'],
  item: ['items', 'item'],
  items: ['item'],
  cup: ['cups', 'cup'],
  cups: ['cup'],
  m3: ['m³'],
  'm³': ['m3'],
};

const EXACT_CONVERSIONS = {
  miles: [{ targetUnit: 'km', multiplier: KM_PER_MILE }],
  mile: [{ targetUnit: 'km', multiplier: KM_PER_MILE }],
  km: [{ targetUnit: 'miles', multiplier: 1 / KM_PER_MILE }],
  mwh: [{ targetUnit: 'kwh', multiplier: 1000 }],
  g: [{ targetUnit: 'kg', multiplier: 0.001 }],
  kg: [{ targetUnit: 'g', multiplier: 1000 }],
  ml: [
    { targetUnit: 'litres', multiplier: 0.001 },
    { targetUnit: 'liters', multiplier: 0.001 },
  ],
};

function pickLatestFactor(catalog, normalizedType, normalizedUnit) {
  const matches = (catalog || []).filter((item) => {
    if (!item) return false;
    const t = String(item.activityType || '').trim().toLowerCase();
    const u = String(item.unit || '').trim().toLowerCase();
    const val = Number(item.kgCo2ePerUnit);
    return t === normalizedType && u === normalizedUnit && Number.isFinite(val) && val >= 0;
  });
  if (matches.length === 0) return null;
  matches.sort((a, b) => String(b.effectiveDate || '').localeCompare(String(a.effectiveDate || '')));
  return matches[0];
}

/**
 * Resolve an emission factor entry from the backend catalog.
 *
 * @param {Array} catalog - Rows returned by GET /api/emission-factors
 * @param {string} activityType
 * @param {string} unit
 * @returns {{ factor: number, source: string, unit: string, effectiveDate: string, converted: boolean } | null}
 */
export function lookupEmissionFactor(catalog, activityType, unit) {
  if (!Array.isArray(catalog) || !activityType || !unit) return null;
  const normalizedType = String(activityType).trim().toLowerCase();
  const normalizedUnit = String(unit).trim().toLowerCase();
  if (!normalizedType || !normalizedUnit) return null;

  // 1. Direct case-insensitive match
  const direct = pickLatestFactor(catalog, normalizedType, normalizedUnit);
  if (direct) {
    return {
      factor: Number(direct.kgCo2ePerUnit),
      source: direct.source || 'Backend catalog',
      unit: direct.unit,
      effectiveDate: direct.effectiveDate || '',
      converted: false,
    };
  }

  // 2. Same-dimension unit aliases (multiplier = 1)
  for (const alias of UNIT_ALIASES[normalizedUnit] || []) {
    const aliased = pickLatestFactor(catalog, normalizedType, alias.toLowerCase());
    if (aliased) {
      return {
        factor: Number(aliased.kgCo2ePerUnit),
        source: aliased.source || 'Backend catalog',
        unit: aliased.unit,
        effectiveDate: aliased.effectiveDate || '',
        converted: false,
      };
    }
  }

  // 3. Exact physical unit conversions only
  for (const rule of EXACT_CONVERSIONS[normalizedUnit] || []) {
    const base = pickLatestFactor(catalog, normalizedType, rule.targetUnit.toLowerCase());
    if (base) {
      return {
        factor: Number(base.kgCo2ePerUnit) * rule.multiplier,
        source: base.source || 'Backend catalog',
        unit: normalizedUnit,
        effectiveDate: base.effectiveDate || '',
        converted: true,
      };
    }
  }

  return null;
}
