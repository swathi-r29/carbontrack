/**
 * goalHelpers.js
 * ─────────────────────────────────────────────────────────────────────────────
 * Pure local-date, period-range, status, and summary helpers shared by
 * GoalContext, GoalsPage, and OrganisationGoalsPage.
 */

export function formatLocalDateInput(dateObj) {
  const y = dateObj.getFullYear();
  const m = String(dateObj.getMonth() + 1).padStart(2, '0');
  const d = String(dateObj.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function getTodayLocalStr(now = new Date()) {
  return formatLocalDateInput(now);
}

export function parseGoalLocalDate(value) {
  if (!value) return null;
  if (Array.isArray(value) && value.length >= 3) {
    return new Date(value[0], value[1] - 1, value[2]);
  }
  const str = String(value).slice(0, 10);
  const parts = str.split('-').map(Number);
  if (parts.length !== 3 || parts.some(Number.isNaN)) return null;
  return new Date(parts[0], parts[1] - 1, parts[2]);
}

export function getPeriodDates(period, now = new Date()) {
  const p = String(period || 'monthly').toLowerCase();
  let start = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  let end = new Date(now.getFullYear(), now.getMonth(), now.getDate());

  if (p === 'weekly') {
    const day = now.getDay();
    const diffToMonday = now.getDate() - day + (day === 0 ? -6 : 1);
    start = new Date(now.getFullYear(), now.getMonth(), diffToMonday);
    end = new Date(now.getFullYear(), now.getMonth(), diffToMonday + 6);
  } else if (p === 'monthly') {
    start = new Date(now.getFullYear(), now.getMonth(), 1);
    end = new Date(now.getFullYear(), now.getMonth() + 1, 0);
  } else if (p === 'quarterly') {
    const quarter = Math.floor(now.getMonth() / 3);
    start = new Date(now.getFullYear(), quarter * 3, 1);
    end = new Date(now.getFullYear(), (quarter + 1) * 3, 0);
  } else if (p === 'annual') {
    start = new Date(now.getFullYear(), 0, 1);
    end = new Date(now.getFullYear(), 11, 31);
  }

  return {
    start: formatLocalDateInput(start),
    end: formatLocalDateInput(end),
  };
}

export function daysLeftLocal(endDate, now = new Date()) {
  const end = parseGoalLocalDate(endDate);
  if (!end) return null;
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  return Math.round((end.getTime() - today.getTime()) / 86_400_000);
}

/**
 * Derive UI status key while respecting persisted terminal backend statuses
 * (`ACHIEVED`, `MISSED`, `EXCEEDED`).
 */
export function resolveGoalStatusKey(goal) {
  const backendStatus = String(goal?.status || '').toUpperCase();
  if (backendStatus === 'ACHIEVED') return 'achieved';
  if (backendStatus === 'MISSED') return 'missed';
  if (backendStatus === 'EXCEEDED') return 'exceeded';

  const target = Number(goal?.target ?? goal?.targetKg ?? 0);
  const current = Number(goal?.current ?? goal?.currentKg ?? 0);
  if (!Number.isFinite(target) || target <= 0) return 'on-track';
  const pct = (current / target) * 100;
  if (pct > 100) return 'exceeded';
  if (pct >= 85) return 'warning';
  return 'on-track';
}

export function computeGoalStats(goals = []) {
  let onTrack = 0;
  let warning = 0;
  let exceeded = 0;
  let achieved = 0;
  let missed = 0;

  for (const g of goals || []) {
    const key = resolveGoalStatusKey(g);
    if (key === 'achieved') achieved++;
    else if (key === 'missed') { missed++; exceeded++; }
    else if (key === 'exceeded') exceeded++;
    else if (key === 'warning') warning++;
    else onTrack++;
  }

  return {
    total: (goals || []).length,
    onTrack,
    warning,
    exceeded,
    achieved,
    missed,
  };
}
