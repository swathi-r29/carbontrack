/**
 * ActivityContext.jsx
 * ─────────────────────────────────────────────────────────────
 * Global activity log state.
 *
 * Exposed:
 *   logs            — ActivityLog[]
 *   isLoading       — boolean
 *   fetchLogs()     — async () => void
 *   addLog()        — async (data) => ActivityLog
 *   updateLog()     — async (id, data) => ActivityLog
 *   deleteLog()     — async (id) => void
 *   totalEmissions  — number  (sum of calculatedEmissions)
 */

import { useState, useCallback, useMemo, useContext, useEffect, useRef } from 'react';
import toast from 'react-hot-toast';
import { getActivityLogs, createActivityLog, updateActivityLog, deleteActivityLog } from '@/api';
import { formatError } from '@/utils/errorHandler';
import ActivityContext from './activityContextValue';
import { useAuth } from '@/context/AuthContext';

const normalizeLog = (l) => {
  if (!l) return l;
  let dStr = l.logDate || l.date || '';
  if (Array.isArray(dStr)) {
    dStr = `${dStr[0]}-${String(dStr[1]).padStart(2, '0')}-${String(dStr[2]).padStart(2, '0')}`;
  } else if (typeof dStr === 'string' && dStr.includes('T')) {
    dStr = dStr.split('T')[0];
  }
  return {
    ...l,
    logDate: dStr,
    calculatedEmissions: Number(l.calculatedEmissions ?? l.co2e ?? l.emission ?? 0),
  };
};

/* ─── Provider ──────────────────────────────────────────────────── */
export function ActivityProvider({ children }) {
  const [logs,      setLogs]      = useState([]);
  const [isLoading, setIsLoading] = useState(false);
  const requestVersion = useRef(0);
  const logsLengthRef = useRef(0);
  const { isLoggedIn, user } = useAuth();

  useEffect(() => {
    logsLengthRef.current = logs.length;
  }, [logs.length]);

  /* ── fetch ─────────────────────────────────────────────────── */
  const fetchLogs = useCallback(async () => {
    const version = ++requestVersion.current;
    setIsLoading(true);
    try {
      const data = await getActivityLogs();
      if (version === requestVersion.current) {
        const normalized = Array.isArray(data) ? data.map(normalizeLog) : [];
        setLogs(normalized);
      }
    } catch (err) {
      if (version === requestVersion.current) {
        toast.error(formatError(err, 'Failed to load activity logs'));
      }
    } finally {
      if (version === requestVersion.current) setIsLoading(false);
    }
  }, []);

  // Server data remains permanent; only account-specific in-memory state is
  // cleared on logout. A login or account switch reloads that user's records.
  useEffect(() => {
    requestVersion.current += 1;
    setLogs([]);
    setIsLoading(false);
    if (isLoggedIn && user?.userId) fetchLogs();
  }, [fetchLogs, isLoggedIn, user?.userId]);

  /* ── add ───────────────────────────────────────────────────── */
  const addLog = useCallback(async (logData) => {
    try {
      const rawLog = await createActivityLog(logData);
      const newLog = normalizeLog(rawLog);
      // Prepend normalized server response immediately (no redundant refetch storm)
      setLogs((prev) => [newLog, ...prev]);
      window.dispatchEvent(new CustomEvent('activity-created', { detail: { newLog, logCount: logsLengthRef.current + 1 } }));
      // Refresh goals, challenges, and alerts once after post-commit listeners finish
      setTimeout(() => window.dispatchEvent(new Event('activity-logged')), 600);
      return newLog;
    } catch (err) {
      toast.error(formatError(err, 'Failed to save activity'));
      throw err; // re-throw so the form knows it failed
    }
  }, []);

  /* ── update ────────────────────────────────────────────────── */
  const updateLog = useCallback(async (id, logData) => {
    try {
      const rawLog = await updateActivityLog(id, logData);
      const updated = normalizeLog(rawLog);
      setLogs((prev) => prev.map((l) => (l.id === id ? updated : l)));
      setTimeout(() => window.dispatchEvent(new Event('activity-logged')), 300);
      return updated;
    } catch (err) {
      toast.error(formatError(err, 'Failed to update activity'));
      throw err;
    }
  }, []);

  /* ── delete ────────────────────────────────────────────────── */
  const deleteLog = useCallback(async (id) => {
    try {
      await deleteActivityLog(id);
      setLogs((prev) => prev.filter((l) => l.id !== id));
      setTimeout(() => window.dispatchEvent(new Event('activity-logged')), 300);
      toast.success('Activity deleted');
    } catch (err) {
      toast.error(formatError(err, 'Failed to delete activity'));
      throw err;
    }
  }, []);

  /* ── derived ───────────────────────────────────────────────── */
  const totalEmissions = useMemo(
    () => logs.reduce((sum, l) => sum + (l.calculatedEmissions ?? 0), 0),
    [logs]
  );

  const value = useMemo(() => ({
    logs,
    isLoading,
    fetchLogs,
    addLog,
    updateLog,
    deleteLog,
    totalEmissions,
  }), [logs, isLoading, fetchLogs, addLog, updateLog, deleteLog, totalEmissions]);

  return (
    <ActivityContext.Provider value={value}>
      {children}
    </ActivityContext.Provider>
  );
}

/* ─── Hook ──────────────────────────────────────────────────────── */
export function useActivity() {
  const ctx = useContext(ActivityContext);
  if (!ctx) throw new Error('useActivity must be used within an ActivityProvider');
  return ctx;
}
