/**
 * analyticsHelpers.js
 * Pure date, emission-field, and chart-aggregation helpers shared by
 * DashboardPage and OrganisationAnalyticsPage.
 */

export function getLocalDateStr(record) {
  const d = record?.logDate ?? record?.date;
  if (!d) return '';
  if (Array.isArray(d) && d.length >= 3) {
    return `${d[0]}-${String(d[1]).padStart(2, '0')}-${String(d[2]).padStart(2, '0')}`;
  }
  if (typeof d === 'string') {
    return d.split('T')[0];
  }
  return '';
}

export function formatLocalDate(dateObj) {
  const y = dateObj.getFullYear();
  const m = String(dateObj.getMonth() + 1).padStart(2, '0');
  const day = String(dateObj.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export function parseLocalDate(record) {
  const str = getLocalDateStr(record);
  if (!str) return null;
  const parts = str.split('-').map(Number);
  if (parts.length !== 3 || parts.some(Number.isNaN)) return null;
  return new Date(parts[0], parts[1] - 1, parts[2]);
}

export function getEmissionValue(row) {
  const raw = row?.calculatedEmissions ?? row?.emission ?? row?.emissions ?? 0;
  const num = Number(raw);
  return Number.isFinite(num) ? num : 0;
}

export function aggregateByKey(rows, keyFn, labelField = 'label') {
  if (!Array.isArray(rows) || rows.length === 0) return [];
  const map = new Map();
  for (const row of rows) {
    const key = keyFn(row);
    if (!key) continue;
    map.set(key, (map.get(key) || 0) + getEmissionValue(row));
  }
  return [...map.entries()].map(([label, value]) => ({
    [labelField]: label,
    emissions: Number(value.toFixed(2)),
  }));
}

export function buildBenchmarkSeries(logs = [], platformAverages = [], labels = {}, now = new Date()) {
  const categories = ['transport', 'electricity', 'energy', 'food', 'shopping', 'other'];
  const startOfMonthStr = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-01`;

  const userCatMap = {};
  for (const log of logs || []) {
    const ds = getLocalDateStr(log);
    if (ds && ds >= startOfMonthStr) {
      const cat = String(log.category || 'other').toLowerCase();
      userCatMap[cat] = (userCatMap[cat] || 0) + getEmissionValue(log);
    }
  }

  const platformCatMap = {};
  for (const item of platformAverages || []) {
    const cat = String(item.category || 'other').toLowerCase();
    const avg = Number(item.totalEmissions ?? item.averageEmissions ?? 0);
    platformCatMap[cat] = Number.isFinite(avg) ? avg : 0;
  }

  return categories.map((cat) => ({
    category: labels[cat] || cat,
    userVal: parseFloat((userCatMap[cat] || 0).toFixed(2)),
    avgVal: parseFloat((platformCatMap[cat] || 0).toFixed(2)),
  }));
}

export function computeLocalStreak(logs = [], now = new Date()) {
  if (!Array.isArray(logs) || logs.length === 0) return 0;
  const dates = Array.from(new Set(logs.map(getLocalDateStr).filter(Boolean))).sort().reverse();
  if (dates.length === 0) return 0;

  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  const yesterday = new Date(today);
  yesterday.setDate(today.getDate() - 1);

  const todayStr = formatLocalDate(today);
  const yesterdayStr = formatLocalDate(yesterday);
  if (!dates.includes(todayStr) && !dates.includes(yesterdayStr)) {
    return 0;
  }

  const dateSet = new Set(dates);
  const cursor = dates.includes(todayStr) ? new Date(today) : new Date(yesterday);
  let streak = 0;
  while (dateSet.has(formatLocalDate(cursor))) {
    streak++;
    cursor.setDate(cursor.getDate() - 1);
  }
  return streak;
}
