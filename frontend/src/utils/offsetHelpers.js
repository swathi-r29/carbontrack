/**
 * offsetHelpers.js
 * ─────────────────────────────────────────────────────────────────────────────
 * Pure helpers for the Carbon Offsets Hub. All balances, estimated offsets,
 * and pledges originate from authenticated backend APIs (no localStorage).
 */

export function generateIdempotencyKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `pledge-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export function computeOffsetSummaryView(summary) {
  const grossLoggedEmissionsKg = Math.max(0, Number(summary?.grossLoggedEmissionsKg ?? 0) || 0);
  const estimatedCommittedOffsetKg = Math.max(0, Number(summary?.estimatedCommittedOffsetKg ?? 0) || 0);
  const verifiedOffsetKg = Math.max(0, Number(summary?.verifiedOffsetKg ?? 0) || 0);
  const netEstimatedEmissionsKg = Math.max(0, grossLoggedEmissionsKg - estimatedCommittedOffsetKg);
  const estimatedCoveragePct = grossLoggedEmissionsKg > 0
    ? Math.min(100, Math.round((estimatedCommittedOffsetKg / grossLoggedEmissionsKg) * 100))
    : 0;

  return {
    grossLoggedEmissionsKg,
    estimatedCommittedOffsetKg,
    verifiedOffsetKg,
    netEstimatedEmissionsKg,
    estimatedCoveragePct,
    availablePoints: Math.max(0, Number(summary?.points?.availablePoints ?? 0) || 0),
    earnedFromActivities: Math.max(0, Number(summary?.points?.earnedFromActivities ?? 0) || 0),
    earnedFromChallenges: Math.max(0, Number(summary?.points?.earnedFromChallenges ?? 0) || 0),
    earnedFromBonuses: Math.max(0, Number(summary?.points?.earnedFromBonuses ?? 0) || 0),
    spentOnPledges: Math.max(0, Number(summary?.points?.spentOnPledges ?? 0) || 0),
    bonusClaimedToday: Boolean(summary?.points?.bonusClaimedToday),
    commitments: Array.isArray(summary?.commitments) ? summary.commitments : [],
  };
}
