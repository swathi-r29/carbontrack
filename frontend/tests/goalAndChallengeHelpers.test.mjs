import test from 'node:test';
import assert from 'node:assert/strict';
import {
  getPeriodDates,
  parseGoalLocalDate,
  daysLeftLocal,
  resolveGoalStatusKey,
  computeGoalStats,
} from '../src/utils/goalHelpers.js';

test('getPeriodDates handles daily, weekly, monthly, quarterly, and annual periods in local time', () => {
  // Wednesday 2026-12-30
  const wed = new Date(2026, 11, 30);
  assert.deepEqual(getPeriodDates('daily', wed), { start: '2026-12-30', end: '2026-12-30' });
  assert.deepEqual(getPeriodDates('weekly', wed), { start: '2026-12-28', end: '2027-01-03' });
  assert.deepEqual(getPeriodDates('monthly', wed), { start: '2026-12-01', end: '2026-12-31' });
  assert.deepEqual(getPeriodDates('quarterly', wed), { start: '2026-10-01', end: '2026-12-31' });
  assert.deepEqual(getPeriodDates('annual', wed), { start: '2026-01-01', end: '2026-12-31' });

  // Sunday 2027-01-03 belongs to Mon 2026-12-28 .. Sun 2027-01-03 week
  const sun = new Date(2027, 0, 3);
  assert.deepEqual(getPeriodDates('weekly', sun), { start: '2026-12-28', end: '2027-01-03' });
});

test('parseGoalLocalDate and daysLeftLocal avoid UTC drift and handle Java LocalDate arrays', () => {
  const now = new Date(2026, 11, 30);
  assert.equal(daysLeftLocal('2026-12-30', now), 0);
  assert.equal(daysLeftLocal([2026, 12, 31], now), 1);
  assert.equal(daysLeftLocal('2026-12-28', now), -2);
  assert.equal(parseGoalLocalDate([2026, 12, 5]).getDate(), 5);
});

test('resolveGoalStatusKey and computeGoalStats preserve terminal statuses and guard divide-by-zero', () => {
  assert.equal(resolveGoalStatusKey({ status: 'ACHIEVED', current: 50, target: 40 }), 'achieved');
  assert.equal(resolveGoalStatusKey({ status: 'MISSED', current: 50, target: 40 }), 'missed');
  assert.equal(resolveGoalStatusKey({ status: 'EXCEEDED', current: 45, target: 40 }), 'exceeded');
  assert.equal(resolveGoalStatusKey({ status: 'ACTIVE', current: 35, target: 40 }), 'warning');
  assert.equal(resolveGoalStatusKey({ status: 'ACTIVE', current: 0, target: 0 }), 'on-track');

  const stats = computeGoalStats([
    { status: 'ACHIEVED', current: 10, target: 20 },
    { status: 'MISSED', current: 30, target: 20 },
    { status: 'ACTIVE', current: 22, target: 20 },
    { status: 'ACTIVE', current: 18, target: 20 },
    { status: 'ACTIVE', current: 0, target: 0 },
  ]);
  assert.deepEqual(stats, {
    total: 5,
    onTrack: 1,
    warning: 1,
    exceeded: 2, // active exceeded + missed
    achieved: 1,
    missed: 1,
  });
});
