import test from 'node:test';
import assert from 'node:assert/strict';
import {
  getLocalDateStr,
  parseLocalDate,
  getEmissionValue,
  aggregateByKey,
  buildBenchmarkSeries,
  computeLocalStreak,
} from '../src/utils/analyticsHelpers.js';

test('getLocalDateStr and parseLocalDate handle empty, string, timestamp, and Java LocalDate array', () => {
  assert.equal(getLocalDateStr(null), '');
  assert.equal(getLocalDateStr({}), '');
  assert.equal(getLocalDateStr({ logDate: '2026-12-30' }), '2026-12-30');
  assert.equal(getLocalDateStr({ logDate: '2026-12-30T14:22:00Z' }), '2026-12-30');
  assert.equal(getLocalDateStr({ logDate: [2026, 12, 5] }), '2026-12-05');

  const parsed = parseLocalDate({ logDate: [2026, 12, 5] });
  assert.equal(parsed.getFullYear(), 2026);
  assert.equal(parsed.getMonth(), 11);
  assert.equal(parsed.getDate(), 5);
});

test('aggregateByKey handles empty, single-record, and multiple-record datasets across emission field names', () => {
  assert.deepEqual(aggregateByKey([], (r) => r.category, 'category'), []);

  const single = [{ category: 'transport', emission: 4.556 }];
  assert.deepEqual(aggregateByKey(single, (r) => r.category, 'category'), [
    { category: 'transport', emissions: 4.56 },
  ]);

  const multi = [
    { category: 'transport', emission: 3.2 },
    { category: 'transport', calculatedEmissions: 1.8 },
    { category: 'electricity', emissions: 6.4 },
    { category: null, emission: 9.0 },
  ];
  assert.deepEqual(aggregateByKey(multi, (r) => r.category, 'category'), [
    { category: 'transport', emissions: 5 },
    { category: 'electricity', emissions: 6.4 },
  ]);
  assert.equal(getEmissionValue({ emission: 2.5 }), 2.5);
  assert.equal(getEmissionValue({ calculatedEmissions: 7.1 }), 7.1);
  assert.equal(getEmissionValue({ emissions: 3.3 }), 3.3);
  assert.equal(getEmissionValue({}), 0);
});

test('buildBenchmarkSeries reads calculatedEmissions and totalEmissions and includes electricity', () => {
  const now = new Date(2026, 11, 30);

  // Empty
  const emptySeries = buildBenchmarkSeries([], [], {}, now);
  assert.ok(emptySeries.some((r) => r.category === 'electricity'));
  assert.ok(emptySeries.every((r) => r.userVal === 0 && r.avgVal === 0));

  // Single current-month log + prior-month log (prior must be excluded)
  const logs = [
    { category: 'electricity', calculatedEmissions: 12.34, logDate: '2026-12-10' },
    { category: 'transport', calculatedEmissions: 5.5, logDate: [2026, 12, 20] },
    { category: 'transport', calculatedEmissions: 99.0, logDate: '2026-11-30' },
  ];
  const averages = [
    { category: 'electricity', totalEmissions: 18.2 },
    { category: 'transport', totalEmissions: 10.5 },
  ];
  const series = buildBenchmarkSeries(logs, averages, { electricity: 'Electricity', transport: 'Transport' }, now);
  const elec = series.find((r) => r.category === 'Electricity');
  const trans = series.find((r) => r.category === 'Transport');

  assert.deepEqual(elec, { category: 'Electricity', userVal: 12.34, avgVal: 18.2 });
  assert.deepEqual(trans, { category: 'Transport', userVal: 5.5, avgVal: 10.5 });
});

test('computeLocalStreak handles empty, single, consecutive, gap, and array dates', () => {
  const now = new Date(2026, 11, 30);
  assert.equal(computeLocalStreak([], now), 0);
  assert.equal(computeLocalStreak([{ logDate: '2026-12-30' }], now), 1);
  assert.equal(computeLocalStreak([{ logDate: '2026-12-29' }], now), 1);
  assert.equal(computeLocalStreak([{ logDate: '2026-12-28' }], now), 0);
  assert.equal(
    computeLocalStreak(
      [
        { logDate: '2026-12-30' },
        { logDate: [2026, 12, 29] },
        { logDate: '2026-12-28' },
        { logDate: '2026-12-26' },
      ],
      now
    ),
    3
  );
});
