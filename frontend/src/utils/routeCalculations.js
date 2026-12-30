/**
 * routeCalculations.js
 * ─────────────────────────────────────────────────────────────────────────────
 * Pure geodesic distance, carpool passenger-sharing, and transit-emission
 * helpers aligned with backend TransportLogRequest & EmissionFactorResolver.
 */

export const CARPOOL_SHAREABLE_MODES = new Set([
  'car',
  'car_petrol',
  'car_diesel',
  'car_electric',
  'car_hybrid',
  'taxi',
]);

export const ANNUAL_COMMUTE_TRIPS = 5 * 52; // 260 trips/year

export function isCarpoolShareableMode(modeId) {
  return CARPOOL_SHAREABLE_MODES.has(String(modeId || '').trim().toLowerCase());
}

/**
 * Great-circle (geodesic / straight-line) Haversine distance in km.
 */
export function calcHaversineKm(lat1, lon1, lat2, lon2) {
  const R = 6371;
  const dLat = ((lat2 - lat1) * Math.PI) / 180;
  const dLon = ((lon2 - lon1) * Math.PI) / 180;
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos((lat1 * Math.PI) / 180) *
      Math.cos((lat2 * Math.PI) / 180) *
      Math.sin(dLon / 2) *
      Math.sin(dLon / 2);
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return Math.max(1, Math.round(R * c));
}

/**
 * Compute per-trip and period emissions for each transit mode using backend
 * catalog factors (`factorMap`). Missing backend factors stay `null` rather
 * than falling back to hardcoded or guessed numbers.
 */
export function calculateRouteModes({
  modes = [],
  factorMap = {},
  distanceKm = 0,
  passengers = 1,
  frequency = 'single',
}) {
  const safeDistance = Math.max(0, Number(distanceKm) || 0);
  const effectivePassengers = Math.max(1, Math.floor(Number(passengers) || 1));
  const multiplier = frequency === 'weekly' ? ANNUAL_COMMUTE_TRIPS : 1;

  const computed = modes.map((mode) => {
    const entry = factorMap[mode.backendMode] ?? null;
    const factor = entry && typeof entry.factor === 'number' && Number.isFinite(entry.factor)
      ? entry.factor
      : null;
    const shareable = isCarpoolShareableMode(mode.backendMode);
    const passDivisor = shareable ? effectivePassengers : 1;
    const perTripEmissions = factor == null ? null : (factor * safeDistance) / passDivisor;
    const totalPeriodEmissions = perTripEmissions == null ? null : perTripEmissions * multiplier;

    return {
      ...mode,
      factor,
      factorSource: entry?.source ?? null,
      shareable,
      appliedPassengers: passDivisor,
      perTripEmissions,
      totalPeriodEmissions,
    };
  });

  const petrolMode = computed.find((m) => m.id === 'car_petrol');
  const maxEmissions = computed.reduce(
    (max, m) => (m.perTripEmissions != null && m.perTripEmissions > max ? m.perTripEmissions : max),
    0
  ) || 1;

  return {
    modes: computed,
    petrolBaseline: petrolMode ? petrolMode.perTripEmissions : null,
    maxEmissions,
  };
}

/**
 * Build the backend payload for `POST /api/activity-logs/transport`.
 * Passes `passengers` for carpool-shareable modes so the backend computes
 * authoritative passenger-km while keeping the full trip distance in notes.
 */
export function buildRouteLogPayload({
  mode,
  distanceKm,
  passengers = 1,
  originText = '',
  destText = '',
  logDate,
}) {
  const effectivePassengers = Math.max(1, Math.floor(Number(passengers) || 1));
  const shareable = isCarpoolShareableMode(mode.backendMode);
  const payload = {
    transportMode: mode.backendMode,
    distance: Number(distanceKm),
    unit: 'km',
    logDate: logDate || new Date().toISOString().split('T')[0],
    notes: `Route: ${originText} to ${destText} (${distanceKm} km via ${mode.title})`,
  };
  if (shareable && effectivePassengers > 1) {
    payload.passengers = effectivePassengers;
  }
  return payload;
}
