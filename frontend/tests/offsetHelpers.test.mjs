import test from 'node:test';
import assert from 'node:assert/strict';
import { computeOffsetSummaryView, generateIdempotencyKey } from '../src/utils/offsetHelpers.js';

test('computeOffsetSummaryView keeps verifiedOffsetKg distinct from estimated pledges and handles empty data', () => {
  const empty = computeOffsetSummaryView(null);
  assert.equal(empty.grossLoggedEmissionsKg, 0);
  assert.equal(empty.estimatedCommittedOffsetKg, 0);
  assert.equal(empty.verifiedOffsetKg, 0);
  assert.equal(empty.availablePoints, 0);
  assert.deepEqual(empty.commitments, []);

  const populated = computeOffsetSummaryView({
    grossLoggedEmissionsKg: 200,
    estimatedCommittedOffsetKg: 50,
    verifiedOffsetKg: 0,
    points: {
      earnedFromActivities: 300,
      earnedFromChallenges: 150,
      earnedFromBonuses: 150,
      spentOnPledges: 250,
      availablePoints: 350,
      bonusClaimedToday: true,
    },
    commitments: [{ id: 1, referenceId: 'CT-SIM-2026-1234ABCD' }],
  });

  assert.equal(populated.estimatedCoveragePct, 25);
  assert.equal(populated.netEstimatedEmissionsKg, 150);
  assert.equal(populated.verifiedOffsetKg, 0);
  assert.equal(populated.availablePoints, 350);
  assert.equal(populated.bonusClaimedToday, true);
  assert.equal(populated.commitments.length, 1);
});

test('generateIdempotencyKey returns unique non-empty keys', () => {
  const k1 = generateIdempotencyKey();
  const k2 = generateIdempotencyKey();
  assert.ok(k1 && k1.length >= 10);
  assert.notEqual(k1, k2);
});
