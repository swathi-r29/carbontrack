/**
 * OffsetHubPage.jsx — Carbon Offset Simulation & Eco-Points Pledge Hub
 * ─────────────────────────────────────────────────────────────────────────────
 * Backed by authenticated database APIs (/api/offsets/**).
 * Clearly distinguishes estimated/simulated Eco-Points pledges from verified
 * real-world carbon credits (verifiedOffsetKg is transparently 0.0 kg CO2e).
 */

import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Trees, Sun, Wind, Waves, Droplets, Award, Sparkles, Plus,
  CheckCircle2, Download, FileCheck, HeartHandshake, Coins,
  AlertCircle, Trash2, Loader2,
} from 'lucide-react';
import { toast } from 'react-hot-toast';
import confetti from 'canvas-confetti';
import { jsPDF } from 'jspdf';

import { useAuth } from '@/context/AuthContext';
import {
  getOffsetProjects,
  getOffsetSummary,
  createOffsetCommitment,
  deleteOffsetCommitment,
  claimOffsetDailyBonus,
} from '@/api/offsetApi';
import { computeOffsetSummaryView, generateIdempotencyKey } from '@/utils/offsetHelpers';
import { Card, Badge, Button } from '@/components/ui';
import { formatEmission, formatDate } from '@/utils/formatters';

const ICON_MAP = {
  trees: { Icon: Trees, emoji: '🌲', badgeVariant: 'success' },
  sun: { Icon: Sun, emoji: '☀️', badgeVariant: 'warning' },
  waves: { Icon: Waves, emoji: '🌊', badgeVariant: 'info' },
  wind: { Icon: Wind, emoji: '💨', badgeVariant: 'success' },
  droplets: { Icon: Droplets, emoji: '💧', badgeVariant: 'info' },
};

function renderSimulationRecordCanvas(record, recipientName) {
  const canvas = document.createElement('canvas');
  const w = 1600;
  const h = 1000;
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext('2d');

  ctx.fillStyle = '#f8fafc';
  ctx.fillRect(0, 0, w, h);

  ctx.strokeStyle = '#0f766e';
  ctx.lineWidth = 10;
  ctx.strokeRect(32, 32, w - 64, h - 64);

  ctx.strokeStyle = '#cbd5e1';
  ctx.lineWidth = 2;
  ctx.strokeRect(56, 56, w - 112, h - 112);

  ctx.fillStyle = '#fef3c7';
  ctx.fillRect(360, 96, 880, 56);
  ctx.fillStyle = '#92400e';
  ctx.font = 'bold 22px sans-serif';
  ctx.textAlign = 'center';
  ctx.fillText('SIMULATED ECO-POINTS PLEDGE — NOT A VERIFIED CARBON CREDIT', w / 2, 132);

  ctx.fillStyle = '#0f172a';
  ctx.font = 'bold 54px Georgia, serif';
  ctx.fillText('CLIMATE PLEDGE SUMMARY', w / 2, 260);

  ctx.fillStyle = '#475569';
  ctx.font = '500 26px sans-serif';
  ctx.fillText('Recorded in CarbonTrack for', w / 2, 340);

  ctx.fillStyle = '#0f766e';
  ctx.font = 'bold 58px Georgia, serif';
  ctx.fillText(recipientName || 'Member', w / 2, 430);

  ctx.fillStyle = '#334155';
  ctx.font = 'normal 28px sans-serif';
  ctx.fillText(
    `Estimated offset pledge: ${formatEmission(Number(record.estimatedOffsetKg || 0))} (${record.units} ${record.unitName})`,
    w / 2,
    530
  );
  ctx.fillText(
    `Project model: ${record.projectTitle}`,
    w / 2,
    585
  );
  ctx.fillText(
    `Eco-Points redeemed: ${record.pointsCost} pts  •  Date: ${formatDate(record.pledgeDate)}`,
    w / 2,
    640
  );

  ctx.fillStyle = '#0f172a';
  ctx.font = 'bold 24px monospace';
  ctx.fillText(`REFERENCE ID: ${record.referenceId}`, w / 2, 760);

  ctx.fillStyle = '#64748b';
  ctx.font = 'italic 20px sans-serif';
  ctx.fillText(
    'Academic simulation record only. No payment was processed and no real-world carbon credit was certified or retired.',
    w / 2,
    870
  );

  return canvas;
}

export default function OffsetHubPage() {
  const { t } = useTranslation();
  const { user } = useAuth();
  const requestVersion = useRef(0);

  const [projects, setProjects] = useState([]);
  const [summaryRaw, setSummaryRaw] = useState(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');

  const [selectedProject, setSelectedProject] = useState(null);
  const [quantity, setQuantity] = useState(1);
  const [idempotencyKey, setIdempotencyKey] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [claimingBonus, setClaimingBonus] = useState(false);
  const [removingId, setRemovingId] = useState(null);
  const [recordModalData, setRecordModalData] = useState(null);
  const [recipientName, setRecipientName] = useState('');

  const loadData = useCallback(async () => {
    const version = ++requestVersion.current;
    setLoading(true);
    setLoadError('');
    try {
      const [projList, summary] = await Promise.all([
        getOffsetProjects(),
        getOffsetSummary(),
      ]);
      if (version !== requestVersion.current) return;
      setProjects(projList);
      setSummaryRaw(summary);
    } catch (err) {
      if (version !== requestVersion.current) return;
      console.error('Failed to load Offset Hub:', err);
      setLoadError(err?.response?.data?.error || 'Could not load offset catalog and pledges from server.');
    } finally {
      if (version === requestVersion.current) setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadData();
    const handleActivityLogged = () => loadData();
    window.addEventListener('activity-logged', handleActivityLogged);
    return () => {
      requestVersion.current += 1;
      window.removeEventListener('activity-logged', handleActivityLogged);
    };
  }, [loadData, user?.userId]);

  const view = useMemo(() => computeOffsetSummaryView(summaryRaw), [summaryRaw]);

  const openPledgeModal = (project) => {
    setSelectedProject(project);
    setQuantity(1);
    setIdempotencyKey(generateIdempotencyKey());
  };

  const handleClaimDailyBonus = async () => {
    if (view.bonusClaimedToday || claimingBonus) return;
    setClaimingBonus(true);
    try {
      await claimOffsetDailyBonus();
      confetti({ particleCount: 40, spread: 50, origin: { y: 0.7 } });
      toast.success(t('offsetPage.bonusSuccess', { defaultValue: 'Claimed +150 Eco-Points daily bonus!' }));
      await loadData();
    } catch (err) {
      toast.error(err?.response?.data?.error || 'Daily bonus could not be claimed.');
    } finally {
      setClaimingBonus(false);
    }
  };

  const handleCommitOffset = async () => {
    if (!selectedProject || submitting) return;
    const cost = selectedProject.pointsPerUnit * quantity;
    if (view.availablePoints < cost) {
      toast.error(
        t('offsetPage.notEnoughPoints', {
          needed: cost,
          have: view.availablePoints,
          defaultValue: `Not enough Eco-Points (need ${cost}, available ${view.availablePoints}).`,
        })
      );
      return;
    }

    setSubmitting(true);
    try {
      const created = await createOffsetCommitment({
        projectCode: selectedProject.code,
        units: quantity,
        idempotencyKey,
      });
      confetti({ particleCount: 70, spread: 65, origin: { y: 0.6 } });
      toast.success(
        `Saved simulated pledge for ${formatEmission(Number(created.estimatedOffsetKg || 0), 2, t)} (${created.pointsCost} pts).`
      );
      setSelectedProject(null);
      setRecipientName(user?.fullName || user?.username || 'Member');
      setRecordModalData(created);
      await loadData();
    } catch (err) {
      toast.error(err?.response?.data?.error || 'Failed to save offset pledge.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleRemovePledge = async (id) => {
    setRemovingId(id);
    try {
      await deleteOffsetCommitment(id);
      toast.success('Simulated pledge removed and Eco-Points restored.');
      await loadData();
    } catch (err) {
      toast.error(err?.response?.data?.error || 'Failed to remove pledge.');
    } finally {
      setRemovingId(null);
    }
  };

  const handleExportRecord = (format) => {
    if (!recordModalData) return;
    const safeName = (recipientName || user?.username || 'Member').trim();
    const canvas = renderSimulationRecordCanvas(recordModalData, safeName);
    const dataUrl = canvas.toDataURL('image/png', 1.0);
    const slug = safeName.replace(/[^a-zA-Z0-9_-]/g, '_') || 'Member';
    if (format === 'png') {
      const link = document.createElement('a');
      link.download = `CarbonTrack_Offset_Pledge_${slug}.png`;
      link.href = dataUrl;
      link.click();
      toast.success('Downloaded simulated pledge summary (PNG).');
    } else {
      const pdf = new jsPDF({ orientation: 'landscape', unit: 'mm', format: 'a4' });
      pdf.addImage(dataUrl, 'PNG', 10, 15, 277, 173);
      pdf.save(`CarbonTrack_Offset_Pledge_${slug}.pdf`);
      toast.success('Downloaded simulated pledge summary (PDF).');
    }
  };

  return (
    <div className="space-y-6 pb-12">
      {/* Hero Banner */}
      <div className="relative overflow-hidden rounded-2xl bg-gradient-to-r from-emerald-600 via-teal-600 to-cyan-600 dark:from-emerald-900/90 dark:via-teal-900/90 dark:to-cyan-900/90 p-6 sm:p-8 text-white shadow-xl">
        <div className="relative z-10 max-w-3xl">
          <div className="inline-flex items-center gap-2 rounded-full bg-white/20 px-3 py-1 text-xs font-semibold backdrop-blur-md mb-3">
            <Sparkles className="h-3.5 w-3.5" />
            <span>{t('offsetPage.heroBadge', { defaultValue: 'Eco-Points Simulation Hub' })}</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight">
            {t('offsetPage.heroTitle', { defaultValue: 'Carbon Offsets Hub' })}
          </h1>
          <p className="mt-2 text-sm sm:text-base text-emerald-50 opacity-95 leading-relaxed">
            {t('offsetPage.heroSubtitle', {
              defaultValue: 'Redeem server-tracked Eco-Points earned from logged activities and completed challenges into persistent simulated climate pledges.',
            })}
          </p>
        </div>
      </div>

      {/* Honest Simulation Disclaimer */}
      <div className="flex items-start gap-2.5 rounded-2xl border border-amber-200 dark:border-amber-800/60 bg-amber-50 dark:bg-amber-950/30 p-3.5 text-xs text-amber-900 dark:text-amber-200">
        <AlertCircle className="h-4 w-4 mt-0.5 shrink-0" />
        <span>
          <strong>Simulation &amp; Estimated Values Only:</strong> Pledges saved here are stored in your CarbonTrack account as estimated Eco-Points commitments. No payment is collected, and no real-world carbon credits are certified, purchased, or retired (Verified Offsets: <strong>0.00 kg CO₂e</strong>).
        </span>
      </div>

      {loadError && (
        <div className="flex items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 dark:border-rose-900 dark:bg-rose-950/30 p-3 text-xs text-rose-700 dark:text-rose-300">
          <span>{loadError}</span>
          <Button size="xs" variant="outline" onClick={loadData}>Retry</Button>
        </div>
      )}

      {loading ? (
        <div className="flex items-center justify-center py-12 gap-2 text-sm text-slate-500">
          <Loader2 className="h-5 w-5 animate-spin" />
          <span>Loading your offset balance and catalog…</span>
        </div>
      ) : (
        <>
          {/* Summary KPI & Eco-Points */}
          <div className="grid gap-6 md:grid-cols-12">
            <Card className="md:col-span-7 p-6 border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 shadow-sm flex flex-col justify-between">
              <div>
                <div className="flex items-center justify-between mb-4">
                  <h2 className="text-lg font-bold text-slate-900 dark:text-white flex items-center gap-2">
                    <HeartHandshake className="h-5 w-5 text-emerald-500" />
                    {t('offsetPage.netZeroTitle', { defaultValue: 'Footprint vs. Estimated Pledges' })}
                  </h2>
                  <Badge variant={view.estimatedCoveragePct >= 100 && view.grossLoggedEmissionsKg > 0 ? 'info' : 'warning'}>
                    {view.estimatedCoveragePct}% Estimated Coverage
                  </Badge>
                </div>

                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 p-4 rounded-xl bg-slate-50 dark:bg-slate-800/80 border border-slate-100 dark:border-slate-700/50 mb-5">
                  <div>
                    <span className="text-[10px] font-bold uppercase tracking-wider text-slate-500 block">Gross Logged</span>
                    <span className="text-base font-extrabold text-slate-900 dark:text-white mt-0.5 block">
                      {formatEmission(view.grossLoggedEmissionsKg, 2, t)}
                    </span>
                  </div>
                  <div>
                    <span className="text-[10px] font-bold uppercase tracking-wider text-amber-600 dark:text-amber-400 block">Simulated Pledges</span>
                    <span className="text-base font-extrabold text-amber-600 dark:text-amber-400 mt-0.5 block">
                      -{formatEmission(view.estimatedCommittedOffsetKg, 2, t)}
                    </span>
                  </div>
                  <div>
                    <span className="text-[10px] font-bold uppercase tracking-wider text-slate-500 block">Verified Offsets</span>
                    <span className="text-base font-extrabold text-slate-600 dark:text-slate-300 mt-0.5 block">
                      {formatEmission(view.verifiedOffsetKg, 2, t)}
                    </span>
                  </div>
                  <div>
                    <span className="text-[10px] font-bold uppercase tracking-wider text-slate-500 block">Est. Remaining</span>
                    <span className="text-base font-extrabold text-emerald-600 dark:text-emerald-400 mt-0.5 block">
                      {formatEmission(view.netEstimatedEmissionsKg, 2, t)}
                    </span>
                  </div>
                </div>

                <div className="w-full h-3 bg-slate-200 dark:bg-slate-700 rounded-full overflow-hidden">
                  <div
                    className="h-full bg-gradient-to-r from-emerald-500 to-teal-400 transition-all duration-700 rounded-full"
                    style={{ width: `${view.estimatedCoveragePct}%` }}
                  />
                </div>
              </div>
              <p className="text-[11px] text-slate-500 mt-4 pt-3 border-t border-slate-100 dark:border-slate-800">
                Estimated Remaining = max(0, Gross Logged Emissions − Simulated Pledges). Verified real-world reductions remain 0.00 kg CO₂e.
              </p>
            </Card>

            <Card className="md:col-span-5 p-6 border border-slate-200 dark:border-slate-800 bg-gradient-to-br from-slate-900 to-slate-800 text-white flex flex-col justify-between shadow-sm">
              <div>
                <div className="flex items-center justify-between mb-4">
                  <span className="text-xs font-bold uppercase tracking-wider text-emerald-400 flex items-center gap-1.5">
                    <Coins className="h-4 w-4 text-amber-400" />
                    {t('offsetPage.myEcoPoints', { defaultValue: 'Server-Tracked Eco-Points' })}
                  </span>
                  <Badge variant="warning">DB Backed</Badge>
                </div>

                <div className="flex items-center justify-between gap-2 mb-4">
                  <div>
                    <p className="text-xs text-slate-400">{t('offsetPage.availablePoints', { defaultValue: 'Available Balance' })}</p>
                    <p className="text-3xl font-extrabold text-amber-400 mt-0.5">
                      🪙 {view.availablePoints.toLocaleString()}
                    </p>
                  </div>
                  <Button
                    size="xs"
                    variant={view.bonusClaimedToday ? 'ghost' : 'outline'}
                    disabled={view.bonusClaimedToday || claimingBonus}
                    onClick={handleClaimDailyBonus}
                    className="gap-1 text-[11px] font-bold text-amber-300 border-amber-400/40"
                  >
                    {view.bonusClaimedToday ? (
                      <>
                        <CheckCircle2 className="h-3 w-3 text-emerald-400" />
                        Claimed Today
                      </>
                    ) : (
                      <>
                        <Sparkles className="h-3 w-3" />
                        +150 Daily Bonus
                      </>
                    )}
                  </Button>
                </div>

                <div className="p-3.5 rounded-xl bg-white/5 border border-white/10 space-y-1.5 text-xs">
                  <div className="flex justify-between">
                    <span className="text-slate-400">Logged Activities:</span>
                    <span className="font-bold text-white">+{view.earnedFromActivities.toLocaleString()}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">Completed Challenges:</span>
                    <span className="font-bold text-white">+{view.earnedFromChallenges.toLocaleString()}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">Daily Bonuses:</span>
                    <span className="font-bold text-white">+{view.earnedFromBonuses.toLocaleString()}</span>
                  </div>
                  <div className="flex justify-between pt-1 border-t border-white/10">
                    <span className="text-slate-300 font-semibold">Redeemed on Pledges:</span>
                    <span className="font-bold text-rose-300">-{view.spentOnPledges.toLocaleString()}</span>
                  </div>
                </div>
              </div>
            </Card>
          </div>

          {/* Demo Project Catalog */}
          <div>
            <h2 className="text-xl font-extrabold text-slate-900 dark:text-white mb-1">
              {t('offsetPage.certifiedProjects', { defaultValue: 'Estimated Offset Project Models (Demo Catalog)' })}
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400 mb-4">
              Illustrative Indian climate project templates for Eco-Points simulation. Not affiliated with or certified by external registries.
            </p>

            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
              {projects.map((proj) => {
                const visual = ICON_MAP[proj.iconKey] || ICON_MAP.trees;
                return (
                  <Card
                    key={proj.code}
                    className="p-5 border border-slate-200 dark:border-slate-800 hover:border-emerald-500/50 transition-all shadow-sm flex flex-col justify-between bg-white dark:bg-slate-900"
                  >
                    <div>
                      <div className="flex items-start gap-3 mb-3">
                        <div className="p-3 rounded-xl bg-emerald-50 dark:bg-emerald-950/60 text-2xl">
                          {visual.emoji}
                        </div>
                        <div>
                          <h3 className="font-bold text-slate-900 dark:text-white text-base leading-tight">
                            {proj.title}
                          </h3>
                          <p className="text-[11px] text-slate-500 mt-0.5">📍 {proj.location}</p>
                        </div>
                      </div>

                      <p className="text-xs text-slate-600 dark:text-slate-400 mb-4 leading-relaxed">
                        {proj.description}
                      </p>

                      <div className="p-3 rounded-xl bg-slate-50 dark:bg-slate-800/80 mb-4 border border-slate-100 dark:border-slate-700/50 space-y-1.5 text-xs">
                        <div className="flex justify-between">
                          <span className="text-slate-500">Est. Offset Rate:</span>
                          <span className="font-extrabold text-emerald-600 dark:text-emerald-400">
                            ~{proj.estimatedKgCo2ePerUnit} kg CO₂e / unit
                          </span>
                        </div>
                        <div className="flex justify-between">
                          <span className="text-slate-500">Eco-Points Cost:</span>
                          <span className="font-bold text-amber-600 dark:text-amber-400">
                            🪙 {proj.pointsPerUnit} pts / unit
                          </span>
                        </div>
                        <div className="flex justify-between pt-1 border-t border-slate-200 dark:border-slate-700 text-[11px]">
                          <span className="text-slate-500">Status:</span>
                          <span className="font-semibold text-amber-600 dark:text-amber-400">Estimated (Demo)</span>
                        </div>
                      </div>
                    </div>

                    <div className="pt-2 border-t border-slate-100 dark:border-slate-800 flex items-center justify-between">
                      <Badge variant={visual.badgeVariant}>{proj.category}</Badge>
                      <Button
                        size="sm"
                        variant="primary"
                        onClick={() => openPledgeModal(proj)}
                        className="gap-1.5 text-xs font-bold"
                      >
                        <Plus className="h-3.5 w-3.5" />
                        <span>Simulate Pledge</span>
                      </Button>
                    </div>
                  </Card>
                );
              })}
            </div>
          </div>

          {/* Persisted Pledge History */}
          <Card className="p-6 border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 shadow-sm">
            <h2 className="text-lg font-bold text-slate-900 dark:text-white flex items-center gap-2 mb-1">
              <Award className="h-5 w-5 text-emerald-500" />
              My Saved Offset Pledges
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400 mb-4">
              Stored securely in your CarbonTrack database account.
            </p>

            {view.commitments.length === 0 ? (
              <div className="text-center py-8 text-slate-500 text-sm">
                No offset pledges recorded yet. Earn Eco-Points by logging activities or completing challenges.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="bg-slate-50 dark:bg-slate-800 text-slate-500 font-bold uppercase tracking-wider">
                    <tr>
                      <th className="py-3 px-4 rounded-l-lg">Date</th>
                      <th className="py-3 px-4">Project Model</th>
                      <th className="py-3 px-4">Units / Cost</th>
                      <th className="py-3 px-4">Est. Offset</th>
                      <th className="py-3 px-4">Status</th>
                      <th className="py-3 px-4">Reference ID</th>
                      <th className="py-3 px-4 rounded-r-lg text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-slate-800 font-medium">
                    {view.commitments.map((off) => (
                      <tr key={off.id} className="hover:bg-slate-50/50 dark:hover:bg-slate-800/50">
                        <td className="py-3 px-4 text-slate-600 dark:text-slate-400">{formatDate(off.pledgeDate)}</td>
                        <td className="py-3 px-4 font-bold text-slate-900 dark:text-white">{off.projectTitle}</td>
                        <td className="py-3 px-4 text-slate-700 dark:text-slate-300">
                          {off.units} {off.unitName} (🪙 {off.pointsCost} pts)
                        </td>
                        <td className="py-3 px-4 font-extrabold text-amber-600 dark:text-amber-400">
                          ~{formatEmission(Number(off.estimatedOffsetKg || 0), 2, t)}
                        </td>
                        <td className="py-3 px-4">
                          <Badge variant="warning" size="xs">Simulated Pledge</Badge>
                        </td>
                        <td className="py-3 px-4 font-mono text-slate-500">{off.referenceId}</td>
                        <td className="py-3 px-4 text-right whitespace-nowrap space-x-1.5">
                          <Button
                            size="xs"
                            variant="outline"
                            onClick={() => {
                              setRecipientName(user?.fullName || user?.username || 'Member');
                              setRecordModalData(off);
                            }}
                            className="gap-1 text-xs"
                          >
                            <FileCheck className="h-3.5 w-3.5 text-emerald-500" />
                            Summary
                          </Button>
                          <Button
                            size="xs"
                            variant="ghost"
                            disabled={removingId === off.id}
                            onClick={() => handleRemovePledge(off.id)}
                            className="text-rose-600 hover:bg-rose-50 dark:hover:bg-rose-950/30"
                            aria-label="Remove simulated pledge"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </Button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Card>
        </>
      )}

      {/* Pledge Confirmation Modal */}
      {selectedProject && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/60 backdrop-blur-sm p-4">
          <div className="w-full max-w-md rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-6 shadow-2xl space-y-5">
            <div className="flex items-center justify-between border-b border-slate-100 dark:border-slate-800 pb-3">
              <h3 className="text-lg font-bold text-slate-900 dark:text-white">
                Simulate Offset Pledge
              </h3>
              <button
                type="button"
                disabled={submitting}
                onClick={() => setSelectedProject(null)}
                className="text-slate-400 hover:text-slate-600 font-bold"
              >
                ✕
              </button>
            </div>

            <div>
              <p className="font-extrabold text-slate-900 dark:text-white text-base">{selectedProject.title}</p>
              <p className="text-xs text-slate-500">📍 {selectedProject.location} • Estimated demo model</p>
            </div>

            <div className="space-y-2">
              <div className="flex justify-between items-center text-xs font-bold">
                <span className="text-slate-600 dark:text-slate-400">Units (1–20):</span>
                <span className="text-emerald-600 dark:text-emerald-400 text-sm">
                  {quantity} {selectedProject.unitName}
                </span>
              </div>
              <input
                type="range"
                min="1"
                max="20"
                value={quantity}
                onChange={(e) => setQuantity(Number(e.target.value))}
                className="w-full h-2 bg-slate-200 dark:bg-slate-700 rounded-lg appearance-none cursor-pointer accent-emerald-500"
              />
            </div>

            <div className="p-4 rounded-xl bg-slate-50 dark:bg-slate-800/80 border border-slate-200 dark:border-slate-700 space-y-2 text-xs">
              <div className="flex justify-between">
                <span className="text-slate-500">Estimated Offset:</span>
                <span className="font-extrabold text-amber-600 dark:text-amber-400">
                  ~{formatEmission(selectedProject.estimatedKgCo2ePerUnit * quantity, 2, t)}
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-500">Eco-Points Cost:</span>
                <span className="font-bold text-slate-900 dark:text-white">
                  🪙 {selectedProject.pointsPerUnit * quantity} pts
                </span>
              </div>
              <div className="flex justify-between pt-1 border-t border-slate-200 dark:border-slate-700">
                <span className="text-slate-500">Your Available Balance:</span>
                <span className="font-bold text-emerald-600 dark:text-emerald-400">
                  🪙 {view.availablePoints} pts
                </span>
              </div>
            </div>

            <div className="flex gap-3 pt-2">
              <Button variant="outline" className="flex-1" disabled={submitting} onClick={() => setSelectedProject(null)}>
                Cancel
              </Button>
              <Button
                variant="primary"
                className="flex-1 font-bold gap-1.5"
                disabled={submitting || view.availablePoints < selectedProject.pointsPerUnit * quantity}
                onClick={handleCommitOffset}
              >
                {submitting ? <Loader2 className="h-4 w-4 animate-spin" /> : <CheckCircle2 className="h-4 w-4" />}
                Save Pledge
              </Button>
            </div>
          </div>
        </div>
      )}

      {/* Honest Simulation Pledge Summary Modal */}
      {recordModalData && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/85 backdrop-blur-sm p-4 overflow-y-auto">
          <div className="w-full max-w-2xl space-y-4">
            <div className="rounded-xl bg-white text-slate-900 border-4 border-teal-700 p-6 shadow-2xl space-y-3 text-center">
              <div className="inline-block rounded-full bg-amber-100 text-amber-900 px-3 py-1 text-[10px] font-extrabold uppercase tracking-wider">
                Simulated Eco-Points Pledge — Not a Verified Carbon Credit
              </div>
              <h2 className="text-2xl font-serif font-black tracking-wide text-slate-900">
                Climate Pledge Summary
              </h2>
              <p className="text-xs text-slate-500">Recorded in CarbonTrack for</p>
              <input
                type="text"
                value={recipientName}
                onChange={(e) => setRecipientName(e.target.value)}
                className="text-2xl font-bold text-teal-800 bg-transparent border-b border-slate-300 text-center focus:outline-none px-4 py-1"
                placeholder="Member Name"
              />
              <p className="text-sm text-slate-700 pt-2">
                Estimated offset pledge: <strong>{formatEmission(Number(recordModalData.estimatedOffsetKg || 0), 2, t)}</strong>{' '}
                ({recordModalData.units} {recordModalData.unitName})
              </p>
              <p className="text-xs text-slate-600">
                {recordModalData.projectTitle} • {recordModalData.pointsCost} Eco-Points • {formatDate(recordModalData.pledgeDate)}
              </p>
              <div className="pt-3 border-t border-slate-200 flex flex-col sm:flex-row justify-between gap-2 text-[11px] font-mono text-slate-500">
                <span>Status: SIMULATED_PLEDGE</span>
                <span className="font-bold text-teal-800">REF: {recordModalData.referenceId}</span>
                <span>Verified CO₂e: 0.00 kg</span>
              </div>
              <p className="text-[10px] italic text-slate-400">
                Academic simulation record only. No payment was processed and no real-world carbon credit was certified or retired.
              </p>
            </div>

            <div className="flex flex-col sm:flex-row gap-3">
              <Button variant="outline" className="bg-white/90 text-slate-900" onClick={() => setRecordModalData(null)}>
                Close
              </Button>
              <Button variant="outline" className="flex-1 bg-amber-400 text-slate-950 font-bold gap-2 border-amber-500" onClick={() => handleExportRecord('png')}>
                <Download className="h-4 w-4" />
                Download PNG
              </Button>
              <Button variant="primary" className="flex-1 font-bold gap-2" onClick={() => handleExportRecord('pdf')}>
                <Download className="h-4 w-4" />
                Download PDF
              </Button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
