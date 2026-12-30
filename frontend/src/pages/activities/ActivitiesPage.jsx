/**
 * ActivitiesPage.jsx — full Activity Logging module
 *
 * Sections:
 *  1. Page header + summary KPIs
 *  2. Category mini-bar chart
 *  3. Log Activity Form (inline, below header on mobile / side panel on desktop)
 *     - Category tabs (Transport / Electricity / Food / Shopping / Energy)
 *     - Activity type dropdown (filtered per category)
 *     - Quantity input + unit dropdown
 *     - Date picker
 *     - Notes textarea
 *     - Real-time CO₂ preview panel
 *  4. Filters (search + category + date range)
 *  5. Activity table with sort, badge, delete
 */

import { useEffect, useState, useMemo, useCallback, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import toast from 'react-hot-toast';
import { motion } from 'framer-motion';
import { DotLottieReact } from '@lottiefiles/dotlottie-react';
import {
  Plus, Search, Filter, Trash2, Pencil, Leaf,
  ChevronDown, X, SlidersHorizontal,
  CalendarDays, FileText, Zap, Camera, UploadCloud, Sparkles, Loader2, CheckCircle2,
} from 'lucide-react';

import { useActivity } from '@/context/ActivityContext';
import { getEmissionFactors } from '@/api/emissionFactorApi';
import activityService from '@/services/api/activityService';
import { activityLogSchema } from '@/utils/validators';
import { formatEmission, formatDate, capitalize } from '@/utils/formatters';
import { parseReceiptWithOCR } from '@/utils/receiptParser';
import {
  ACTIVITY_CATEGORIES, CATEGORY_META,
  CATEGORY_TAB_ORDER, TYPE_MAP,
} from '@/constants/activities';
import {
  Button, Card, Badge, Table, Input,
  Select, EmptyState, StatCard, Modal,
} from '@/components/ui';
import EmissionsBarChart from '@/components/charts/EmissionsBarChart';

/* ═══════════════════════════════════════════════════════════════
   Constants & helpers
   ═══════════════════════════════════════════════════════════════ */

const BADGE_VARIANT = {
  transport:   'green',
  electricity: 'yellow',
  food:        'teal',
  shopping:    'purple',
  energy:      'red',
};

const _now = new Date();
const today = `${_now.getFullYear()}-${String(_now.getMonth() + 1).padStart(2, '0')}-${String(_now.getDate()).padStart(2, '0')}`;

/** Category i18n keys helper */
const CAT_KEY_MAP = {
  transport:   'activitiesPage.catTransport',
  electricity: 'activitiesPage.catElectricity',
  food:        'activitiesPage.catFood',
  shopping:    'activitiesPage.catShopping',
  energy:      'activitiesPage.catEnergy',
};

/** Build category tabs in fixed order */
const CAT_TABS = CATEGORY_TAB_ORDER.map((key) => {
  const cat  = ACTIVITY_CATEGORIES.find((c) => c.value === key);
  const meta = CATEGORY_META[key] ?? {};
  return { key, label: cat?.label ?? key, emoji: cat?.emoji ?? '•', meta };
});

/** Table column definitions */
const COLUMNS = [
  {
    key: 'logDate', header: 'Date', sortable: true,
    render: (v) => (
      <span className="text-slate-600 dark:text-slate-400 tabular-nums text-xs">
        {formatDate(v)}
      </span>
    ),
  },
  {
    key: 'category', header: 'Category', sortable: true,
    render: (v, row) => {
      const type = (row?.activityType || '').toLowerCase();
      const isHomeEnergy = v === 'energy' || type.includes('gas') || type.includes('oil') || type.includes('lpg') || type.includes('propane') || type.includes('wood') || type.includes('coal');
      const catKey = isHomeEnergy ? 'energy' : (v || 'electricity');
      const meta = CATEGORY_META[catKey] || CATEGORY_META.electricity;

      return (
        <Badge variant={meta.badge || BADGE_VARIANT[catKey] || 'slate'} size="sm" dot>
          {meta.emoji} {meta.label}
        </Badge>
      );
    },
  },
  {
    key: 'activityLabel', header: 'Activity', sortable: true,
    render: (v, row) => (
      <span className="font-medium text-slate-800 dark:text-slate-200">
        {v ?? row.activityType?.replace(/_/g, ' ')}
      </span>
    ),
  },
  {
    key: 'amount', header: 'Amount', sortable: true, align: 'right',
    render: (v, row) => (
      <span className="tabular-nums text-slate-600 dark:text-slate-400">
        {v} {row.unit}
      </span>
    ),
  },
  {
    key: 'calculatedEmissions', header: 'CO₂e', sortable: true, align: 'right',
    render: (v) => {
      const color =
        v > 50  ? 'text-red-600 dark:text-red-400' :
        v > 10  ? 'text-amber-600 dark:text-amber-400' :
                  'text-green-700 dark:text-green-400';
      return (
        <span className={`font-semibold tabular-nums ${color}`}>
          {formatEmission(v)}
        </span>
      );
    },
  },
  {
    key: 'notes', header: 'Notes',
    render: (v) => (
      <span className="text-xs text-slate-400 dark:text-slate-500 truncate max-w-[120px] block">
        {v || '—'}
      </span>
    ),
  },
];

/* ═══════════════════════════════════════════════════════════════
   CO₂ Preview Panel
   ═══════════════════════════════════════════════════════════════ */
function Co2Preview({ activityType, amount, unit, factor, isFactorLoading }) {
  const { t } = useTranslation();
  const type   = TYPE_MAP[activityType];
  const kg     = factor == null ? 0 : Number(amount) * factor;
  const hasVal = activityType && amount > 0 && factor != null;

  const equiv    = kg > 0 ? [
    { label: 'km driven (petrol)',    val: (kg / 0.18).toFixed(0)  },
    { label: 'smartphone charges',    val: Math.round(kg / 0.008)  },
    { label: 'tree-days to absorb',   val: Math.round(kg / 0.027)  },
  ] : [];

  const level =
    !hasVal          ? null :
    kg === 0         ? 'zero' :
    kg < 2           ? 'low'  :
    kg < 10          ? 'mid'  :
    kg < 50          ? 'high' : 'very-high';

  const levelCfg = {
    zero:      { label: 'Net zero',    color: 'text-green-600',  bar: 'bg-green-500',  bg: 'bg-green-50  dark:bg-green-900/20'  },
    low:       { label: 'Low impact',  color: 'text-green-600',  bar: 'bg-green-500',  bg: 'bg-green-50  dark:bg-green-900/20'  },
    mid:       { label: 'Moderate',    color: 'text-amber-600',  bar: 'bg-amber-500',  bg: 'bg-amber-50  dark:bg-amber-900/20'  },
    high:      { label: 'High impact', color: 'text-orange-600', bar: 'bg-orange-500', bg: 'bg-orange-50 dark:bg-orange-900/20' },
    'very-high':{ label: 'Very high',  color: 'text-red-600',    bar: 'bg-red-500',    bg: 'bg-red-50    dark:bg-red-900/20'    },
  };
  const cfg = level ? levelCfg[level] : null;
  const barPct = Math.min(100, (kg / 100) * 100);

  return (
    <div className={`rounded-2xl border p-4 transition-all duration-300 ${
      cfg ? `${cfg.bg} border-slate-200 dark:border-slate-700` :
      'bg-slate-50 dark:bg-slate-800/40 border-slate-200 dark:border-slate-700'
    }`}>
      <div className="flex items-center gap-2 mb-3">
        <Leaf className="h-4 w-4 text-green-600 dark:text-green-400 shrink-0" aria-hidden="true" />
        <p className="text-xs font-semibold text-slate-600 dark:text-slate-400 uppercase tracking-wide">
          Real-time CO₂ Preview
        </p>
      </div>

      {isFactorLoading ? (
        <p className="text-sm text-slate-400 dark:text-slate-500 text-center py-3">
          Loading the current backend emission factor…
        </p>
      ) : factor == null && activityType ? (
        <p className="text-sm text-amber-600 dark:text-amber-400 text-center py-3">
          No backend emission factor is configured for this activity and unit.
        </p>
      ) : !hasVal ? (
        <p className="text-sm text-slate-400 dark:text-slate-500 text-center py-3">
          Enter an amount to see the estimated CO₂ impact
        </p>
      ) : (
        <>
          {/* Big number */}
          <div className="flex items-end gap-2 mb-3">
            <span className={`text-3xl font-bold tabular-nums leading-none ${cfg?.color ?? 'text-slate-700 dark:text-slate-200'}`}>
              {formatEmission(kg)}
            </span>
            {cfg && (
              <Badge
                variant={
                  level === 'low' || level === 'zero' ? 'green' :
                  level === 'mid'                     ? 'yellow' :
                  level === 'high'                    ? 'orange' : 'red'
                }
                size="xs"
              >
                {cfg.label}
              </Badge>
            )}
          </div>

          {/* Bar */}
          <div className="h-2 w-full rounded-full bg-slate-200 dark:bg-slate-700 overflow-hidden mb-3">
            <div
              className={`h-full rounded-full transition-all duration-500 ${cfg?.bar ?? 'bg-slate-400'}`}
              style={{ width: `${barPct}%` }}
              role="progressbar"
              aria-valuenow={Math.round(barPct)}
              aria-valuemin={0}
              aria-valuemax={100}
            />
          </div>

          {/* Factor info */}
          {type && (
            <p className="text-xs text-slate-500 dark:text-slate-400 mb-3 leading-relaxed">
              {factor} kg CO₂e per {unit} · {type.description}
            </p>
          )}

          {/* Equivalences */}
          {equiv.length > 0 && (
            <div className="space-y-1.5 pt-3 border-t border-slate-200/60 dark:border-slate-700/60">
              <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400 mb-1">Equivalent to</p>
              {equiv.map(({ label, val }) => (
                <div key={label} className="flex items-center justify-between text-xs">
                  <span className="text-slate-500 dark:text-slate-400">{label}</span>
                  <span className="font-semibold text-slate-700 dark:text-slate-300 tabular-nums">{val}</span>
                </div>
              ))}
            </div>
          )}
        </>
      )}
    </div>
  );
}

/* ═══════════════════════════════════════════════════════════════
   Receipt Scan Modal Component
   ═══════════════════════════════════════════════════════════════ */
function ReceiptScanModal({ isOpen, onClose, onScanComplete }) {
  const { t } = useTranslation();
  const [file, setFile] = useState(null);
  const [preview, setPreview] = useState(null);
  const [isScanning, setIsScanning] = useState(false);
  const [scanResult, setScanResult] = useState(null);
  const [error, setError] = useState(null);
  const fileInputRef = useRef(null);

  const handleFileChange = (e) => {
    const selected = e.target.files?.[0];
    if (selected) {
      setFile(selected);
      setPreview(URL.createObjectURL(selected));
      setScanResult(null);
      setError(null);
    }
  };

  const handleScan = async () => {
    if (!file) return;
    setIsScanning(true);
    setError(null);
    try {
      // 1. Run dynamic client-side OCR on the actual uploaded image
      const dynamicResult = await parseReceiptWithOCR(file);
      if (dynamicResult && dynamicResult.items && dynamicResult.items.length > 0) {
        setScanResult(dynamicResult);
        return;
      }

      // 2. Fallback to API scan if OCR has no items
      const result = await activityService.scanReceipt(file);
      setScanResult(result);
    } catch (err) {
      console.error('Scan error:', err);
      // Try fallback parsing
      try {
        const fallbackRes = await activityService.scanReceipt(file);
        setScanResult(fallbackRes);
      } catch {
        setError('Failed to process image with AI. Please try another photo.');
      }
    } finally {
      setIsScanning(false);
    }
  };

  const handleApply = () => {
    if (scanResult) {
      onScanComplete(scanResult);
      handleReset();
      onClose();
    }
  };

  const handleReset = () => {
    setFile(null);
    setPreview(null);
    setScanResult(null);
    setError(null);
    setIsScanning(false);
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={() => { handleReset(); onClose(); }}
      title="📷 AI Receipt & Utility Bill Scanner"
      size="md"
    >
      <div className="space-y-4">
        <p className="text-xs text-slate-500 dark:text-slate-400">
          Upload a utility bill, fuel invoice, or grocery receipt. CarbonBot AI (Gemini 2.5 Flash) will analyze the image and automatically extract the log details for you.
        </p>

        {!preview ? (
          <div
            onClick={() => fileInputRef.current?.click()}
            className="border-2 border-dashed border-slate-300 dark:border-slate-700 hover:border-green-500 dark:hover:border-green-500 rounded-2xl p-8 text-center cursor-pointer transition-colors bg-slate-50 dark:bg-slate-800/40"
          >
            <UploadCloud className="h-10 w-10 text-slate-400 dark:text-slate-500 mx-auto mb-2" />
            <p className="text-sm font-semibold text-slate-700 dark:text-slate-200">
              Click to upload image file
            </p>
            <p className="text-xs text-slate-400 dark:text-slate-500 mt-1">
              Supports JPEG, PNG, WEBP (bills, fuel tickets, grocery receipts)
            </p>
            <input
              ref={fileInputRef}
              type="file"
              accept="image/*"
              className="hidden"
              onChange={handleFileChange}
            />
          </div>
        ) : (
          <div className="space-y-3">
            <div className="relative rounded-2xl overflow-hidden max-h-48 border border-slate-200 dark:border-slate-700 bg-slate-900 flex items-center justify-center">
              <img src={preview} alt="Receipt preview" className="object-contain max-h-48 w-full" />
              <button
                type="button"
                onClick={handleReset}
                className="absolute top-2 right-2 rounded-full p-1 bg-slate-900/70 text-white hover:bg-slate-900 cursor-pointer"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            {!scanResult && !isScanning && (
              <Button
                variant="primary"
                fullWidth
                leftIcon={<Sparkles className="h-4 w-4" />}
                onClick={handleScan}
              >
                Analyze Bill with Gemini AI
              </Button>
            )}

            {isScanning && (
              <div className="flex flex-col items-center justify-center py-4 space-y-2">
                <Loader2 className="h-8 w-8 text-green-600 animate-spin" />
                <p className="text-xs font-semibold text-slate-600 dark:text-slate-300">
                  Scanning image with Gemini 2.5 Flash AI...
                </p>
              </div>
            )}

            {error && (
              <div className="p-3 rounded-xl bg-red-50 dark:bg-red-900/20 text-red-600 dark:text-red-400 text-xs">
                {error}
              </div>
            )}

            {scanResult && (
              <div className="p-4 rounded-2xl bg-green-50 dark:bg-green-900/20 border border-green-200 dark:border-green-800/40 space-y-3">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2 text-green-700 dark:text-green-400 font-bold text-sm">
                    <CheckCircle2 className="h-5 w-5 shrink-0" />
                    <span>
                      {scanResult.items && scanResult.items.length > 0
                        ? `Extracted All ${scanResult.items.length} Items from ${scanResult.merchant || 'Receipt'}`
                        : 'Successfully Extracted Receipt Data!'}
                    </span>
                  </div>
                  <span className="text-xs text-slate-500 font-medium">{scanResult.logDate}</span>
                </div>

                {/* Multi-item breakdown list */}
                {scanResult.items && scanResult.items.length > 0 ? (
                  <div className="space-y-2 border-t border-green-200/60 dark:border-green-800/40 pt-2">
                    {scanResult.items.map((item, idx) => {
                      // Scientifically calibrated emission factors for prepared restaurant dishes
                      let est = 1.0;
                      const noteLow = (item.notes || '').toLowerCase();
                      const isBiryani = noteLow.includes('biryani') || noteLow.includes('biriyani');
                      const isCurry = noteLow.includes('kadai') || noteLow.includes('curry');

                      if (item.activityType === 'lamb' || item.activityType === 'mutton') {
                        est = isBiryani ? item.amount * 6.8 : item.amount * 39.2;
                      } else if (item.activityType === 'chicken') {
                        est = isCurry ? item.amount * 4.0 : item.amount * 6.9;
                      } else if (item.activityType === 'beef') {
                        est = item.amount * 27.0;
                      } else if (item.activityType === 'vegetables') {
                        est = noteLow.includes('pulao') || noteLow.includes('rice') ? item.amount * 1.8 : item.amount * 1.9;
                      } else if (item.activityType === 'water_bottle') {
                        est = item.amount * 0.09;
                      } else if (item.activityType === 'beverages') {
                        est = item.amount * 0.18;
                      } else if (item.activityType === 'grid') {
                        est = item.amount * 0.233;
                      } else if (item.activityType === 'car_petrol') {
                        est = item.amount * 0.18;
                      }

                      return (
                        <div key={idx} className="flex items-center justify-between bg-white dark:bg-slate-900/80 p-2.5 rounded-xl border border-green-100 dark:border-green-900/40 text-xs hover:border-green-300 dark:hover:border-green-700 transition-colors group">
                          <div className="flex items-center gap-2.5">
                            <span className="flex h-5 w-5 items-center justify-center rounded-full bg-green-100 dark:bg-green-900/50 text-[10px] font-bold text-green-700 dark:text-green-300">
                              {idx + 1}
                            </span>
                            <div>
                              <p className="font-bold text-slate-800 dark:text-slate-100">{item.notes || item.activityType}</p>
                              <p className="text-[10px] text-slate-400 capitalize">{item.category} · {item.activityType}</p>
                            </div>
                          </div>
                          <div className="flex items-center gap-3">
                            <div className="text-right">
                              <span className="font-bold text-slate-700 dark:text-slate-200 block">{item.amount} {item.unit}</span>
                              <span className="text-[10px] text-emerald-600 dark:text-emerald-400 font-extrabold">
                                ~{est.toFixed(2)} kg CO₂e
                              </span>
                            </div>
                            <button
                              type="button"
                              onClick={() => {
                                const nextItems = scanResult.items.filter((_, i) => i !== idx);
                                setScanResult({ ...scanResult, items: nextItems });
                              }}
                              className="p-1 text-slate-300 hover:text-red-500 rounded transition-colors opacity-60 hover:opacity-100"
                              title="Delete Item"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          </div>
                        </div>
                      );
                    })}

                    {/* Total Estimated Footprint */}
                    <div className="flex items-center justify-between pt-2 border-t border-dashed border-green-300 dark:border-green-700 text-xs font-bold">
                      <span className="text-slate-700 dark:text-slate-200">Total Receipt Footprint:</span>
                      <span className="text-emerald-600 dark:text-emerald-400 text-sm font-extrabold">
                        ~{scanResult.items.reduce((sum, it) => {
                          let est = 1.0;
                          const noteLow = (it.notes || '').toLowerCase();
                          const isBiryani = noteLow.includes('biryani') || noteLow.includes('biriyani') || it.activityType === 'lamb';
                          const isCurry = noteLow.includes('kadai') || noteLow.includes('curry') || it.activityType === 'chicken';

                          if (it.activityType === 'lamb' || it.activityType === 'mutton') {
                            est = isBiryani ? it.amount * 6.8 : it.amount * 39.2;
                          } else if (it.activityType === 'chicken') {
                            est = isCurry ? it.amount * 4.0 : it.amount * 6.9;
                          } else if (it.activityType === 'beef') {
                            est = it.amount * 27.0;
                          } else if (it.activityType === 'vegetables') {
                            est = noteLow.includes('pulao') || noteLow.includes('rice') ? it.amount * 1.8 : it.amount * 1.9;
                          } else if (it.activityType === 'dairy') {
                            est = it.amount * 3.2;
                          } else if (it.activityType === 'water_bottle') {
                            est = it.amount * 0.09;
                          } else if (it.activityType === 'beverages') {
                            est = it.amount * 0.18;
                          } else if (it.activityType === 'grid') {
                            est = it.amount * 0.233;
                          } else if (it.activityType === 'car_petrol') {
                            est = it.amount * 0.18;
                          }
                          return sum + est;
                        }, 0).toFixed(2)} kg CO₂e
                      </span>
                    </div>
                  </div>
                ) : (
                  <div className="grid grid-cols-2 gap-2 text-xs">
                    <div>
                      <span className="text-slate-400 block">Category</span>
                      <span className="font-semibold capitalize text-slate-700 dark:text-slate-200">{scanResult.category}</span>
                    </div>
                    <div>
                      <span className="text-slate-400 block">Activity Type</span>
                      <span className="font-semibold text-slate-700 dark:text-slate-200">{scanResult.activityType}</span>
                    </div>
                    <div>
                      <span className="text-slate-400 block">Quantity</span>
                      <span className="font-bold text-green-600 dark:text-green-400">{scanResult.amount} {scanResult.unit}</span>
                    </div>
                    <div>
                      <span className="text-slate-400 block">Date</span>
                      <span className="font-semibold text-slate-700 dark:text-slate-200">{scanResult.logDate}</span>
                    </div>
                  </div>
                )}

                <div className="flex gap-2 pt-1">
                  {scanResult.items && scanResult.items.length > 0 ? (
                    <Button
                      variant="primary"
                      fullWidth
                      leftIcon={<Sparkles className="h-4 w-4" />}
                      onClick={() => {
                        onScanComplete(scanResult, true); // Batch log mode
                        handleReset();
                        onClose();
                      }}
                    >
                      Log All {scanResult.items.length} Items to Tracker
                    </Button>
                  ) : (
                    <Button
                      variant="primary"
                      fullWidth
                      leftIcon={<Sparkles className="h-4 w-4" />}
                      onClick={handleApply}
                    >
                      Auto-fill Form with these Details
                    </Button>
                  )}
                </div>
              </div>
            )}
          </div>
        )}
      </div>
    </Modal>
  );
}

/* ═══════════════════════════════════════════════════════════════
   Log Activity Form
   ═══════════════════════════════════════════════════════════════ */
function LogActivityForm({ onSaved, onCancel, defaultCategory, streak = 0, scannedData = null, editingLog = null }) {
  const { t } = useTranslation();
  const [activeTab, setActiveTab] = useState(editingLog?.category ?? defaultCategory ?? CAT_TABS[0].key);
  const [emissionFactors, setEmissionFactors] = useState([]);
  const [isFactorLoading, setIsFactorLoading] = useState(true);

  const {
    register,
    handleSubmit,
    watch,
    setValue,
    reset,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(activityLogSchema),
    defaultValues: {
      category:    defaultCategory ?? CAT_TABS[0].key,
      activityType:'',
      amount:      '',
      unit:        '',
      logDate:     today,
      notes:       '',
    },
  });

  const activityType = watch('activityType');
  const amount       = watch('amount');
  const unit         = watch('unit');

  useEffect(() => {
    let active = true;
    setIsFactorLoading(true);
    getEmissionFactors()
      .then((data) => {
        if (active) setEmissionFactors(data);
      })
      .catch((error) => {
        console.error('Failed to load emission-factor catalog', error);
        if (active) {
          setEmissionFactors([]);
          toast.error('Could not load emission factors. Activity preview is unavailable.');
        }
      })
      .finally(() => {
        if (active) setIsFactorLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  /* Handle pre-filling form from OCR scan result or editing an existing log */
  useEffect(() => {
    const prefill = editingLog ?? scannedData;
    if (prefill) {
      if (prefill.category) {
        setActiveTab(prefill.category);
        setValue('category', prefill.category, { shouldValidate: true });
      }
      if (prefill.activityType) setValue('activityType', prefill.activityType, { shouldValidate: true });
      if (prefill.amount !== undefined && prefill.amount !== null && prefill.amount !== '') {
        setValue('amount', String(prefill.amount), { shouldValidate: true });
      }
      if (prefill.unit) setValue('unit', prefill.unit, { shouldValidate: true });
      if (prefill.logDate) setValue('logDate', prefill.logDate, { shouldValidate: true });
      setValue('notes', prefill.notes ?? '', { shouldValidate: false });
    }
  }, [editingLog, scannedData, setValue]);

  /* switch tab → update category field, reset type/unit */
  const handleTabSwitch = useCallback((key) => {
    setActiveTab(key);
    setValue('category',    key,  { shouldValidate: false });
    setValue('activityType','',   { shouldValidate: false });
    setValue('unit',        '',   { shouldValidate: false });
  }, [setValue]);

  /* auto-set unit when type changes */
  useEffect(() => {
    const typeObj = TYPE_MAP[activityType];
    const backendUnits = emissionFactors
      .filter((item) => item.activityType === activityType)
      .map((item) => item.unit);
    const preferredUnit = backendUnits.includes(typeObj?.unit)
      ? typeObj.unit
      : backendUnits[0] ?? typeObj?.unit;
    if (preferredUnit) setValue('unit', preferredUnit, { shouldValidate: false });
  }, [activityType, emissionFactors, setValue]);

  const catDef     = ACTIVITY_CATEGORIES.find((c) => c.value === activeTab);
  const typeOptions = (catDef?.types ?? []).map((tObj) => {
    const translatedLabel = t(`activitiesPage.types.${tObj.value}`, { defaultValue: tObj.label });
    return { value: tObj.value, label: `${tObj.icon}  ${translatedLabel}` };
  });
  const typeObj    = TYPE_MAP[activityType];
  const backendUnits = emissionFactors
    .filter((item) => item.activityType === activityType)
    .map((item) => item.unit);
  const availableUnits = [...new Set(
    backendUnits.length > 0
      ? backendUnits
      : (typeObj?.unitOptions ?? (unit ? [unit] : []))
  )];
  const unitOptions = availableUnits.map((u) => ({ value: u, label: u }));
  const selectedFactor = emissionFactors
    .filter((item) => item.activityType === activityType && item.unit === unit)
    .sort((a, b) => String(b.effectiveDate).localeCompare(String(a.effectiveDate)))[0]
    ?.kgCo2ePerUnit;

  const onSubmit = async (data) => {
    const typeObj2 = TYPE_MAP[data.activityType];
    await onSaved({
      ...data,
      category: activeTab,
      amount: Number(data.amount),
      activityLabel: typeObj2?.label ?? data.activityType,
    });
    reset({ category: activeTab, activityType: '', amount: '', unit: '', logDate: today, notes: '' });
  };

  const onInvalid = (formErrors) => {
    console.warn('Form validation failed:', formErrors);
    const firstKey = Object.keys(formErrors)[0];
    if (firstKey) {
      toast.error(`Please fill ${firstKey}: ${formErrors[firstKey]?.message}`);
    }
  };

  return (
    <div className="flex flex-col gap-5">
      {/* Category tabs */}
      <div
        className="flex gap-1 overflow-x-auto pb-1 scrollbar-hide"
        role="tablist"
        aria-label="Activity category"
      >
        {CAT_TABS.map(({ key, label, emoji, meta: m }) => (
          <button
            key={key}
            type="button"
            role="tab"
            aria-selected={activeTab === key}
            onClick={() => handleTabSwitch(key)}
            className={[
              'flex items-center gap-1.5 whitespace-nowrap rounded-xl px-3.5 py-2',
              'text-sm font-medium border transition-all duration-150 cursor-pointer shrink-0',
              activeTab === key
                ? `${m.bgLight} ${m.border} ${m.iconCls}`
                : 'border-transparent text-slate-500 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800',
            ].join(' ')}
          >
            <span aria-hidden="true">{emoji}</span>
            {t(CAT_KEY_MAP[key]) || label}
          </button>
        ))}
      </div>

      <form onSubmit={handleSubmit(onSubmit, onInvalid)} noValidate id="activity-form">
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
          {/* ── Left: form fields ────────────────────────── */}
          <div className="lg:col-span-2 space-y-4">
            {/* Activity type */}
            <Select
              label={t('activitiesPage.activityTypeLabel', { defaultValue: 'Activity Type' })}
              placeholder={t('activitiesPage.selectActivityPlaceholder', { defaultValue: 'Select an activity…' })}
              required
              options={typeOptions}
              error={errors.activityType?.message}
              {...register('activityType')}
            />

            {/* Amount + Unit */}
            <div className="grid grid-cols-2 gap-3">
              <Input
                label={t('activitiesPage.quantityLabel', { defaultValue: 'Quantity' })}
                type="number"
                min="0.001"
                step="any"
                placeholder="0"
                required
                error={errors.amount?.message}
                hint={unit ? `Measured in ${unit}` : undefined}
                {...register('amount')}
              />
              <div>
                <label className="form-label">
                  {t('activitiesPage.unitLabel', { defaultValue: 'Unit' })} <span className="text-red-500">*</span>
                </label>
                {unitOptions.length > 1 ? (
                  <Select
                    options={unitOptions}
                    error={errors.unit?.message}
                    {...register('unit')}
                  />
                ) : (
                  <Input
                    type="text"
                    placeholder="unit"
                    readOnly={!!typeObj?.unit}
                    error={errors.unit?.message}
                    {...register('unit')}
                  />
                )}
              </div>
            </div>

            {/* Date */}
            <Input
              label={t('activitiesPage.dateLabel', { defaultValue: 'Date' })}
              type="date"
              required
              max={today}
              leftIcon={<CalendarDays className="h-4 w-4" />}
              error={errors.logDate?.message}
              {...register('logDate')}
            />

            {/* Notes */}
            <div className="flex flex-col gap-1.5">
              <label className="form-label flex items-center gap-1.5">
                <FileText className="h-3.5 w-3.5 text-slate-400" aria-hidden="true" />
                {t('activitiesPage.notesLabel', { defaultValue: 'Notes' })}
                <span className="ml-auto text-xs font-normal text-slate-400">
                  {t('activitiesPage.optionalLabel', { defaultValue: 'optional' })}
                </span>
              </label>
              <textarea
                rows={3}
                placeholder={t('activitiesPage.notesPlaceholder', { defaultValue: 'e.g. drive to office, weekly shop…' })}
                maxLength={300}
                className="form-input resize-none"
                aria-label="Notes"
                {...register('notes')}
              />
              {errors.notes && (
                <p role="alert" className="form-error">{errors.notes.message}</p>
              )}
            </div>

            {/* Actions */}
            <div className="flex items-center gap-3 pt-1">
              <Button
                type="submit"
                variant="primary"
                size="md"
                isLoading={isSubmitting}
                leftIcon={editingLog ? <Pencil className="h-4 w-4" /> : <Plus className="h-4 w-4" />}
                className="flex-1 sm:flex-none"
              >
                {isSubmitting ? 'Saving…' : (editingLog ? 'Update Activity' : 'Save Activity')}
              </Button>
              {onCancel && (
                <Button type="button" variant="ghost" size="md" onClick={onCancel}>
                  Cancel
                </Button>
              )}
            </div>
          </div>

          {/* ── Right: streak plant + CO₂ preview ──────────── */}
          <div className="hidden lg:flex flex-col gap-5">

            {/* ── Streak plant card ──────────────────────────── */}
            <div className="rounded-2xl bg-gradient-to-b from-green-50 to-teal-50/60 dark:from-green-900/20 dark:to-teal-900/10 border border-green-200/60 dark:border-green-800/40 p-4 flex flex-col items-center gap-3">
              {/* phase label */}
              <p className="text-[10px] font-semibold uppercase tracking-wider text-green-600 dark:text-green-400">
                {streak === 0 && 'Start logging to grow!'}
                {streak === 1 && '🌱 Day 1 — Sprout'}
                {streak === 2 && '🌿 Day 2 — First Leaf'}
                {streak === 3 && '🪴 Day 3 — Small Branch'}
                {streak === 4 && '🌳 Day 4 — Growing Strong'}
                {streak === 5 && '🌲 Day 5 — Tall Sapling'}
                {streak === 6 && '🎋 Day 6 — Almost Grown'}
                {streak >= 7 && '🌳 Fully Grown!'}
              </p>

              {/* lottie plant */}
              <div className="relative w-24 h-24 flex items-center justify-center">
                <DotLottieReact
                  key="form-plant-lottie"
                  src="/animations/growing-plant.lottie"
                  loop={false}
                  autoplay
                  segment={[0, streak === 0 ? 1 : Math.min(135, Math.round((Math.min(7, streak) / 7) * 135))]}
                  className="w-full h-full"
                />
              </div>

              {/* streak progress dots */}
              <div className="flex items-center gap-1.5">
                {Array.from({ length: 7 }).map((_, i) => (
                  <div
                    key={i}
                    className={[
                      'h-2 rounded-full transition-all duration-300',
                      i < streak
                        ? 'w-4 bg-green-500 dark:bg-green-400'
                        : 'w-2 bg-slate-200 dark:bg-slate-700',
                    ].join(' ')}
                  />
                ))}
              </div>

              <p className="text-xs text-slate-500 dark:text-slate-400 text-center leading-snug">
                {streak === 0
                  ? 'Log today to plant your seed'
                  : streak >= 7
                  ? `${streak}-day streak 🎉 Keep it up!`
                  : `${streak} of 7 days — log every day to grow!`}
              </p>
            </div>

            {/* ── CO₂ preview ────────────────────────────────── */}
            <p className="form-label mb-2">Impact Preview</p>
            <Co2Preview
              activityType={activityType}
              amount={amount}
              unit={unit}
              factor={selectedFactor}
              isFactorLoading={isFactorLoading}
            />
          </div>
        </div>

        {/* Mobile CO₂ preview (below form) */}
        <div className="lg:hidden mt-4">
          <Co2Preview
            activityType={activityType}
            amount={amount}
            unit={unit}
            factor={selectedFactor}
            isFactorLoading={isFactorLoading}
          />
        </div>
      </form>
    </div>
  );
}

/* ═══════════════════════════════════════════════════════════════
   Delete confirmation row action
   ═══════════════════════════════════════════════════════════════ */
function RowActionsCell({ log, onEdit, onDelete }) {
  const [confirm, setConfirm] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const handleConfirm = async () => {
    setDeleting(true);
    try {
      await onDelete(log.id);
      setConfirm(false);
    } catch {
      setConfirm(false);
    } finally {
      setDeleting(false);
    }
  };
  if (confirm) {
    return (
      <div className="flex items-center gap-2">
        <button
          type="button"
          disabled={deleting}
          className="text-xs text-red-600 dark:text-red-400 font-medium hover:underline cursor-pointer disabled:opacity-50"
          onClick={handleConfirm}
        >
          {deleting ? 'Deleting…' : 'Confirm'}
        </button>
        <button
          type="button"
          disabled={deleting}
          className="text-xs text-slate-400 hover:underline cursor-pointer"
          onClick={() => setConfirm(false)}
        >
          Cancel
        </button>
      </div>
    );
  }
  return (
    <div className="flex items-center justify-end gap-1">
      <button
        type="button"
        onClick={() => onEdit(log)}
        className="rounded-lg p-1.5 text-slate-400 hover:bg-green-50 hover:text-green-700 dark:hover:bg-green-900/20 dark:hover:text-green-400 transition-colors cursor-pointer"
        aria-label="Edit activity"
      >
        <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
      </button>
      <button
        type="button"
        onClick={() => setConfirm(true)}
        className="rounded-lg p-1.5 text-slate-400 hover:bg-red-50 hover:text-red-600 dark:hover:bg-red-900/20 dark:hover:text-red-400 transition-colors cursor-pointer"
        aria-label="Delete activity"
      >
        <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
      </button>
    </div>
  );
}

/* ═══════════════════════════════════════════════════════════════
   Main Page
   ═══════════════════════════════════════════════════════════════ */
function formatUnit(unitStr, t) {
  const u = String(unitStr || '').toLowerCase().trim();
  if (t(`activitiesPage.units.${u}`, { defaultValue: '' })) {
    return t(`activitiesPage.units.${u}`);
  }
  return unitStr;
}

function formatActivityLabel(v, row, t) {
  const typeKey = (row?.activityType || '').toLowerCase();
  const labelKey = (v || '').toLowerCase();

  // Try exact lookup in i18n
  if (typeKey && t(`activitiesPage.types.${typeKey}`, { defaultValue: '' })) {
    return t(`activitiesPage.types.${typeKey}`);
  }

  // Check matching keywords in typeKey or labelKey
  const str = `${typeKey} ${labelKey}`;
  if (str.includes('car_petrol') || str.includes('car petrol')) return t('activitiesPage.types.car_petrol');
  if (str.includes('car_diesel') || str.includes('car diesel')) return t('activitiesPage.types.car_diesel');
  if (str.includes('car_electric') || str.includes('car electric')) return t('activitiesPage.types.car_electric');
  if (str.includes('car_hybrid') || str.includes('car hybrid')) return t('activitiesPage.types.car_hybrid');
  if (typeKey === 'car' || labelKey === 'car') return t('activitiesPage.types.car_petrol');
  if (str.includes('water') || str.includes('bottle')) return t('activitiesPage.types.water_bottle');
  if (str.includes('dairy') || str.includes('milk') || str.includes('cheese')) return t('activitiesPage.types.dairy');
  if (str.includes('chicken') || str.includes('poultry')) return t('activitiesPage.types.chicken');
  if (str.includes('beef')) return t('activitiesPage.types.beef');
  if (str.includes('lamb') || str.includes('mutton')) return t('activitiesPage.types.lamb');
  if (str.includes('pork')) return t('activitiesPage.types.pork');
  if (str.includes('fish') || str.includes('seafood')) return t('activitiesPage.types.fish');
  if (str.includes('egg')) return t('activitiesPage.types.eggs');
  if (str.includes('veg')) return t('activitiesPage.types.vegetables');
  if (str.includes('fruit')) return t('activitiesPage.types.fruit');
  if (str.includes('coffee')) return t('activitiesPage.types.coffee');
  if (str.includes('beverage') || str.includes('soda') || str.includes('soft')) return t('activitiesPage.types.beverages');
  if (str.includes('motorcycle') || str.includes('bike')) return t('activitiesPage.types.motorcycle');
  if (str.includes('bus')) return t('activitiesPage.types.bus');
  if (str.includes('train')) return t('activitiesPage.types.train');
  if (str.includes('subway') || str.includes('metro')) return t('activitiesPage.types.subway');
  if (str.includes('flight')) return t('activitiesPage.types.flight_short');
  if (str.includes('electricity') || str.includes('grid')) return t('activitiesPage.types.electricity_grid');
  if (str.includes('solar')) return t('activitiesPage.types.electricity_solar');
  if (str.includes('wind')) return t('activitiesPage.types.electricity_wind');
  if (str.includes('natural_gas') || str.includes('gas')) return t('activitiesPage.types.natural_gas');
  if (str.includes('lpg') || str.includes('propane')) return t('activitiesPage.types.lpg');
  if (str.includes('heating_oil') || str.includes('oil')) return t('activitiesPage.types.heating_oil');
  if (str.includes('wood')) return t('activitiesPage.types.wood_burning');
  if (str.includes('coal')) return t('activitiesPage.types.coal');
  if (str.includes('clothing') || str.includes('clothes')) return t('activitiesPage.types.clothing_new');
  if (str.includes('smartphone') || str.includes('phone')) return t('activitiesPage.types.smartphone');
  if (str.includes('laptop') || str.includes('tablet')) return t('activitiesPage.types.laptop');
  if (str.includes('tv') || str.includes('television')) return t('activitiesPage.types.tv');
  if (str.includes('furniture')) return t('activitiesPage.types.furniture');
  if (str.includes('book') || str.includes('paper')) return t('activitiesPage.types.books');

  return v ?? row?.activityType?.replace(/_/g, ' ');
}

export default function ActivitiesPage() {
  const { t } = useTranslation();
  const { logs, isLoading, fetchLogs, addLog, updateLog, deleteLog, totalEmissions } = useActivity();
  const [formOpen,   setFormOpen]   = useState(false);
  const [search,     setSearch]     = useState('');
  const [catFilter,  setCatFilter]  = useState('');
  const [dateFrom,   setDateFrom]   = useState('');
  const [dateTo,     setDateTo]     = useState('');
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [defaultCat, setDefaultCat] = useState(null);
  const [scanModalOpen, setScanModalOpen] = useState(false);
  const [scannedData, setScannedData] = useState(null);
  const [editingLog, setEditingLog] = useState(null);

  const handleScanComplete = async (data, isBatchMode = false) => {
    const todayStr = new Date().toISOString().split('T')[0];
    if (isBatchMode && data.items && data.items.length > 0) {
      let totalAdded = 0;
      for (const item of data.items) {
        const savedLog = await addLog({
          category: item.category,
          activityType: item.activityType,
          amount: Number(item.amount),
          unit: item.unit,
          logDate: todayStr, // Always set logDate to current date so it instantly reflects on Dashboard & KPIs!
          notes: `${data.merchant ? data.merchant + ' - ' : ''}${item.notes || item.activityType}`,
        });
        totalAdded += Number(savedLog.calculatedEmissions ?? 0);
      }
      toast.success(`Successfully logged ${data.items.length} items (${formatEmission(totalAdded)} CO₂e total)!`);
    } else {
      setScannedData({ ...data, logDate: todayStr });
      setDefaultCat(data.category);
      setFormOpen(true);
      toast.success(`Pre-filled activity log from scanned ${data.category} bill!`);
      setTimeout(() => {
        document.getElementById('activity-form')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
      }, 100);
    }
  };

  useEffect(() => { fetchLogs(); }, [fetchLogs]);

  /* ── calculate user streak ─────────────────────────────────── */
  const streak = useMemo(() => {
    if (!logs || logs.length === 0) return 0;
    const dates = Array.from(
      new Set(
        logs
          .map((l) => {
            const d = l.logDate ?? l.date;
            if (!d) return null;
            if (Array.isArray(d)) {
              const y = d[0];
              const m = String(d[1]).padStart(2, '0');
              const day = String(d[2]).padStart(2, '0');
              return `${y}-${m}-${day}`;
            }
            return d.split('T')[0];
          })
          .filter(Boolean)
      )
    ).sort((a, b) => b.localeCompare(a));

    if (dates.length === 0) return 0;

    const todayStr = new Date().toISOString().split('T')[0];
    const yesterday = new Date();
    yesterday.setDate(yesterday.getDate() - 1);
    const yesterdayStr = yesterday.toISOString().split('T')[0];

    let currentTargetDate = null;
    if (dates.includes(todayStr)) {
      currentTargetDate = new Date();
    } else if (dates.includes(yesterdayStr)) {
      currentTargetDate = yesterday;
    } else {
      return 0;
    }

    let count = 0;
    while (true) {
      const targetStr = currentTargetDate.toISOString().split('T')[0];
      if (dates.includes(targetStr)) {
        count++;
        currentTargetDate.setDate(currentTargetDate.getDate() - 1);
      } else {
        break;
      }
    }
    return count;
  }, [logs]);

  /* ── open form pre-set to a category ──────────────────────── */
  const openWithCategory = (cat) => {
    setDefaultCat(cat);
    setFormOpen(true);
    setTimeout(() => document.getElementById('activity-form')?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 50);
  };

  /* ── filtered logs ─────────────────────────────────────────── */
  const filtered = useMemo(() => {
    let r = [...logs];
    if (search) {
      const q = search.toLowerCase();
      r = r.filter((l) =>
        l.activityType?.toLowerCase().includes(q) ||
        (l.activityLabel ?? '').toLowerCase().includes(q) ||
        l.category?.toLowerCase().includes(q) ||
        (l.notes ?? '').toLowerCase().includes(q)
      );
    }
    if (catFilter) r = r.filter((l) => l.category === catFilter);
    if (dateFrom)  r = r.filter((l) => l.logDate >= dateFrom);
    if (dateTo)    r = r.filter((l) => l.logDate <= dateTo);

    return r.sort((a, b) => {
      const dateA = a.logDate ?? '';
      const dateB = b.logDate ?? '';
      if (dateA !== dateB) {
        return dateB.localeCompare(dateA); // Date descending
      }
      return (b.id ?? 0) - (a.id ?? 0); // ID descending (last added first)
    });
  }, [logs, search, catFilter, dateFrom, dateTo]);

  /* ── bar chart data ────────────────────────────────────────── */
  const barData = useMemo(() => {
    const map = {};
    logs.forEach((l) => {
      const cat = l.category ?? 'other';
      map[cat] = (map[cat] ?? 0) + (l.calculatedEmissions ?? 0);
    });
    return Object.entries(map)
      .map(([cat, v]) => ({
        name: CAT_KEY_MAP[cat] ? t(CAT_KEY_MAP[cat]) : (CATEGORY_META[cat]?.label ?? capitalize(cat)),
        value: +v.toFixed(2),
        category: cat,
      }))
      .sort((a, b) => b.value - a.value);
  }, [logs, t]);

  /* ── KPI values ────────────────────────────────────────────── */
  const getLogDateStr = (l) => {
    const d = l.logDate ?? l.date;
    if (!d) return '';
    if (Array.isArray(d)) {
      return `${d[0]}-${String(d[1]).padStart(2, '0')}-${String(d[2]).padStart(2, '0')}`;
    }
    if (typeof d === 'string') {
      return d.split('T')[0];
    }
    return '';
  };

  const now = new Date();
  const todayStr = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
  const thisMonthPfx = todayStr.slice(0, 7);

  const todayEmissions = logs
    .filter((l) => getLogDateStr(l) === todayStr)
    .reduce((s, l) => s + (l.calculatedEmissions ?? 0), 0);

  const monthEmissions = logs
    .filter((l) => getLogDateStr(l).startsWith(thisMonthPfx))
    .reduce((s, l) => s + (l.calculatedEmissions ?? 0), 0);

  /* ── save handler ──────────────────────────────────────────── */
  const handleSave = async (data) => {
    if (editingLog) {
      const updated = await updateLog(editingLog.id, data);
      toast.success(
        <div>
          <p className="font-semibold">Activity updated!</p>
          <p className="text-xs text-slate-500 mt-0.5">
            {formatEmission(updated.calculatedEmissions)} CO₂e recalculated
          </p>
        </div>
      );
      setEditingLog(null);
      setFormOpen(false);
      return;
    }
    const saved = await addLog(data);
    setCatFilter('');
    setDateFrom('');
    setDateTo('');
    toast.success(
      <div>
        <p className="font-semibold">Activity logged! 🌱</p>
        <p className="text-xs text-slate-500 mt-0.5">
          {formatEmission(saved.calculatedEmissions)} CO₂e added
        </p>
      </div>
    );
    setFormOpen(false);
  };

  const handleEdit = useCallback((log) => {
    setScannedData(null);
    setDefaultCat(log.category);
    setEditingLog(log);
    setFormOpen(true);
    setTimeout(() => document.getElementById('activity-form')?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 50);
  }, []);

  /* ── columns with delete action ────────────────────────────── */
  const tableColumns = useMemo(() => [
    {
      key: 'logDate', header: t('activitiesPage.colDate'), sortable: true,
      render: (v) => (
        <span className="text-slate-600 dark:text-slate-400 tabular-nums text-xs">
          {formatDate(v)}
        </span>
      ),
    },
    {
      key: 'category', header: t('activitiesPage.colCategory'), sortable: true,
      render: (v, row) => {
        const type = (row?.activityType || '').toLowerCase();
        const isHomeEnergy = v === 'energy' || type.includes('gas') || type.includes('oil') || type.includes('lpg') || type.includes('propane') || type.includes('wood') || type.includes('coal');
        const catKey = isHomeEnergy ? 'energy' : (v || 'electricity');
        const meta = CATEGORY_META[catKey] || CATEGORY_META.electricity;
        const catLabel = CAT_KEY_MAP[catKey] ? t(CAT_KEY_MAP[catKey]) : meta.label;

        return (
          <Badge variant={meta.badge || BADGE_VARIANT[catKey] || 'slate'} size="sm" dot>
            {meta.emoji} {catLabel}
          </Badge>
        );
      },
    },
    {
      key: 'activityLabel', header: t('activitiesPage.colActivity'), sortable: true,
      render: (v, row) => (
        <span className="font-medium text-slate-800 dark:text-slate-200">
          {formatActivityLabel(v, row, t)}
        </span>
      ),
    },
    {
      key: 'amount', header: t('activitiesPage.colAmount'), sortable: true, align: 'right',
      render: (v, row) => (
        <span className="tabular-nums text-slate-600 dark:text-slate-400">
          {v} {formatUnit(row.unit, t)}
        </span>
      ),
    },
    {
      key: 'calculatedEmissions', header: t('activitiesPage.colCo2e'), sortable: true, align: 'right',
      render: (v) => {
        const color =
          v > 50  ? 'text-red-600 dark:text-red-400' :
          v > 10  ? 'text-amber-600 dark:text-amber-400' :
                    'text-green-700 dark:text-green-400';
        return (
          <span className={`font-semibold tabular-nums ${color}`}>
            {formatEmission(v)}
          </span>
        );
      },
    },
    {
      key: 'notes', header: t('activitiesPage.colNotes'),
      render: (v) => (
        <span className="text-xs text-slate-400 dark:text-slate-500 truncate max-w-[120px] block">
          {v || '—'}
        </span>
      ),
    },
    {
      key: '_actions', header: '', align: 'right',
      render: (_, row) => <RowActionsCell log={row} onEdit={handleEdit} onDelete={deleteLog} />,
    },
  ], [handleEdit, deleteLog, t]);

  const activeFilterCount = [catFilter, dateFrom, dateTo].filter(Boolean).length;

  return (
    <div className="space-y-6 fade-in">

      {/* ── Page header ──────────────────────────────────────── */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div className="flex items-center gap-3">
          <div>
            <h2 className="text-xl font-bold text-slate-900 dark:text-slate-100">{t('activitiesPage.title')}</h2>
            <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
              {t('activitiesPage.subtitle', { count: logs.length, total: formatEmission(totalEmissions) })}
            </p>
          </div>
          {streak > 0 && (
            <motion.div 
              initial={{ scale: 0.8, opacity: 0 }}
              animate={{ scale: 1, opacity: 1 }}
              transition={{ type: "spring", stiffness: 300, damping: 20 }}
              className="flex items-center gap-3 px-3.5 py-1.5 rounded-2xl bg-gradient-to-r from-green-500/10 to-teal-500/10 border border-green-500/20 dark:border-green-500/30 shadow-sm"
            >
              <div className="w-9 h-9 flex items-center justify-center overflow-hidden rounded-xl bg-white dark:bg-slate-900 border border-green-500/10 shadow-sm relative">
                <DotLottieReact
                  key="streak-badge-plant"
                  src="/animations/growing-plant.lottie"
                  loop={false}
                  autoplay
                  segment={[0, streak === 0 ? 1 : Math.min(135, Math.round((Math.min(7, streak) / 7) * 135))]}
                  className="w-14 h-14 scale-125 object-cover"
                />
              </div>
              <div>
                <p className="text-[10px] uppercase font-bold tracking-wider text-green-600 dark:text-green-400 leading-none">{t('activitiesPage.activeStreak')}</p>
                <p className="text-xs font-black text-slate-800 dark:text-slate-100 mt-1 leading-none">{streak} {streak > 1 ? t('activitiesPage.daysPlural') : t('activitiesPage.days')}</p>
              </div>
            </motion.div>
          )}
        </div>
        <div className="flex items-center gap-2">
          <Button
            variant="outline"
            leftIcon={<Camera className="h-4 w-4 text-green-600 dark:text-green-400" />}
            onClick={() => setScanModalOpen(true)}
          >
            {t('activitiesPage.scanBillReceipt')}
          </Button>
          <Button
            variant="primary"
            leftIcon={<Plus className="h-4 w-4" />}
            onClick={() => { setDefaultCat(null); setScannedData(null); setEditingLog(null); setFormOpen((o) => !o); }}
          >
            {formOpen ? t('activitiesPage.closeForm') : t('activitiesPage.logActivity')}
          </Button>
        </div>
      </div>

      {/* ── KPI strip ────────────────────────────────────────── */}
      <div className="grid grid-cols-2 xl:grid-cols-4 gap-4">
        <StatCard title={t('activitiesPage.today')}        value={formatEmission(todayEmissions)}  icon={Zap}
          iconBg="bg-amber-100 dark:bg-amber-900/30" iconColor="text-amber-600 dark:text-amber-400" />
        <StatCard title={t('activitiesPage.thisMonth')}   value={formatEmission(monthEmissions)}  icon={CalendarDays}
          iconBg="bg-teal-100 dark:bg-teal-900/30"   iconColor="text-teal-600 dark:text-teal-400" />
        <StatCard title={t('activitiesPage.allTime')}     value={formatEmission(totalEmissions)}  icon={Leaf}
          iconBg="bg-green-100 dark:bg-green-900/30" iconColor="text-green-600 dark:text-green-400" />
        <StatCard title={t('activitiesPage.entries')}      value={logs.length}                     icon={FileText}
          iconBg="bg-slate-100 dark:bg-slate-800"    iconColor="text-slate-600 dark:text-slate-400" />
      </div>
      {/* ── Quick-category shortcut strip ────────────────────── */}
      <div className="grid grid-cols-5 gap-3">
        {CAT_TABS.map(({ key, label, emoji, meta }) => {
          const catLabel = CAT_KEY_MAP[key] ? t(CAT_KEY_MAP[key]) : label;
          return (
            <button
              key={key}
              type="button"
              onClick={() => openWithCategory(key)}
              className={[
                'flex flex-col items-center gap-1.5 py-3 rounded-2xl border-2 cursor-pointer',
                'transition-all duration-150 hover:shadow-md hover:-translate-y-0.5 group',
                meta.bgLight, meta.border,
              ].join(' ')}
              aria-label={`Log ${catLabel}`}
            >
              <span className="text-xl leading-none" aria-hidden="true">{emoji}</span>
              <span className={`text-xs font-semibold leading-none ${meta.iconCls}`}>{catLabel}</span>
            </button>
          );
        })}
      </div>

      {/* ── Log Activity form panel ───────────────────────────── */}
      {formOpen && (
        <Card id="activity-form" className="border-green-200 dark:border-green-900/50">
          <Card.Header
            title={editingLog ? 'Edit Activity' : (scannedData ? `Log Activity (Scanned ${capitalize(scannedData.category)})` : t('activitiesPage.logNewActivity'))}
            subtitle={editingLog ? 'Changes recalculate CO₂e on the server.' : t('activitiesPage.fillDetails')}
            icon={editingLog ? Pencil : (scannedData ? Camera : Plus)}
            action={
              <button
                type="button"
                onClick={() => { setEditingLog(null); setFormOpen(false); }}
                className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors cursor-pointer"
                aria-label="Close form"
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </button>
            }
          />
          <LogActivityForm
            onSaved={handleSave}
            onCancel={() => { setEditingLog(null); setFormOpen(false); }}
            defaultCategory={defaultCat}
            streak={streak}
            scannedData={scannedData}
            editingLog={editingLog}
          />
        </Card>
      )}

      {/* ── Category bar chart ───────────────────────────────── */}
      {barData.length > 0 && (
        <Card>
          <Card.Header title={t('activitiesPage.emissionsByCategory')} subtitle={t('activitiesPage.allTimeKgCo2e')} />
          <EmissionsBarChart data={barData} colorByCategory height={180} />
        </Card>
      )}

      {/* ── Filters ──────────────────────────────────────────── */}
      <div className="space-y-3">
        <div className="flex flex-col sm:flex-row gap-3">
          {/* Search */}
          <div className="relative flex-1">
            <Search className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 h-4 w-4 text-slate-400" aria-hidden="true" />
            <input
              type="search"
              placeholder={t('activitiesPage.searchPlaceholder')}
              className="form-input pl-10"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              aria-label="Search activities"
            />
          </div>

          {/* Filter toggle */}
          <button
            type="button"
            onClick={() => setFiltersOpen((o) => !o)}
            className={[
              'flex items-center gap-2 rounded-xl border px-4 py-2.5 text-sm font-medium transition-colors cursor-pointer',
              filtersOpen || activeFilterCount > 0
                ? 'border-green-600 bg-green-50 dark:bg-green-900/20 text-green-700 dark:text-green-400'
                : 'border-slate-300 dark:border-slate-700 text-slate-600 dark:text-slate-400 hover:bg-slate-50 dark:hover:bg-slate-800',
            ].join(' ')}
            aria-expanded={filtersOpen}
          >
            <SlidersHorizontal className="h-4 w-4" aria-hidden="true" />
            {t('activitiesPage.filters')}
            {activeFilterCount > 0 && (
              <span className="flex h-4 w-4 items-center justify-center rounded-full bg-green-600 text-[10px] font-bold text-white">
                {activeFilterCount}
              </span>
            )}
          </button>
        </div>

        {/* Expanded filters */}
        {filtersOpen && (
          <div className="card p-4 grid grid-cols-1 sm:grid-cols-3 gap-4 slide-up">
            {/* Category */}
            <div>
              <label className="form-label flex items-center gap-1.5">
                <Filter className="h-3.5 w-3.5" aria-hidden="true" /> {t('activitiesPage.colCategory')}
              </label>
              <Select
                options={ACTIVITY_CATEGORIES.map((c) => ({
                  value: c.value,
                  label: `${c.emoji}  ${CAT_KEY_MAP[c.value] ? t(CAT_KEY_MAP[c.value]) : c.label}`
                }))}
                placeholder={t('activitiesPage.allCategories')}
                value={catFilter}
                onChange={(e) => setCatFilter(e.target.value)}
              />
            </div>
            {/* Date from */}
            <Input
              label={t('activitiesPage.fromDate')}
              type="date"
              max={dateTo || today}
              leftIcon={<CalendarDays className="h-4 w-4" />}
              value={dateFrom}
              onChange={(e) => setDateFrom(e.target.value)}
            />
            {/* Date to */}
            <Input
              label={t('activitiesPage.toDate')}
              type="date"
              min={dateFrom || undefined}
              max={today}
              leftIcon={<CalendarDays className="h-4 w-4" />}
              value={dateTo}
              onChange={(e) => setDateTo(e.target.value)}
            />
            {/* Clear */}
            {activeFilterCount > 0 && (
              <div className="sm:col-span-3 flex justify-end">
                <button
                  type="button"
                  className="flex items-center gap-1.5 text-xs text-red-600 dark:text-red-400 hover:underline cursor-pointer"
                  onClick={() => { setCatFilter(''); setDateFrom(''); setDateTo(''); }}
                >
                  <X className="h-3.5 w-3.5" aria-hidden="true" /> {t('activitiesPage.clearAllFilters')}
                </button>
              </div>
            )}
          </div>
        )}

        {/* Active filter pills */}
        {activeFilterCount > 0 && !filtersOpen && (
          <div className="flex flex-wrap gap-2">
            {catFilter && (
              <span className="flex items-center gap-1.5 text-xs font-medium px-2.5 py-1 rounded-full bg-green-100 text-green-800 dark:bg-green-900/40 dark:text-green-300">
                {CATEGORY_META[catFilter]?.emoji} {CAT_KEY_MAP[catFilter] ? t(CAT_KEY_MAP[catFilter]) : (CATEGORY_META[catFilter]?.label ?? catFilter)}
                <button type="button" onClick={() => setCatFilter('')} className="cursor-pointer hover:opacity-70">
                  <X className="h-3 w-3" aria-hidden="true" />
                </button>
              </span>
            )}
            {dateFrom && (
              <span className="flex items-center gap-1.5 text-xs font-medium px-2.5 py-1 rounded-full bg-teal-100 text-teal-800 dark:bg-teal-900/40 dark:text-teal-300">
                From {formatDate(dateFrom)}
                <button type="button" onClick={() => setDateFrom('')} className="cursor-pointer hover:opacity-70">
                  <X className="h-3 w-3" aria-hidden="true" />
                </button>
              </span>
            )}
            {dateTo && (
              <span className="flex items-center gap-1.5 text-xs font-medium px-2.5 py-1 rounded-full bg-teal-100 text-teal-800 dark:bg-teal-900/40 dark:text-teal-300">
                To {formatDate(dateTo)}
                <button type="button" onClick={() => setDateTo('')} className="cursor-pointer hover:opacity-70">
                  <X className="h-3 w-3" aria-hidden="true" />
                </button>
              </span>
            )}
          </div>
        )}
      </div>

      {/* ── Table ────────────────────────────────────────────── */}
      <Table
        columns={tableColumns}
        data={filtered}
        isLoading={isLoading}
        emptyTitle={t('activitiesPage.noActivitiesFound')}
        emptyDescription={
          activeFilterCount > 0 || search
            ? t('activitiesPage.tryAdjustingFilters')
            : t('activitiesPage.clickLogFirstEntry')
        }
        zebra
        stickyHeader
      />

      {/* Receipt Scan Modal */}
      <ReceiptScanModal
        isOpen={scanModalOpen}
        onClose={() => setScanModalOpen(false)}
        onScanComplete={handleScanComplete}
      />
    </div>
  );
}
