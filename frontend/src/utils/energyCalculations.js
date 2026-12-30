/**
 * energyCalculations.js
 * ─────────────────────────────────────────────────────────────────────────────
 * Pure household energy, tariff, rooftop solar offset, and carbon calculations
 * shared by EnergySimulatorPage and its unit tests.
 */

export const SOLAR_KWH_PER_KW_MONTH = 120; // ~4 kWh/kW/day
export const FRIDGE_DUTY_CYCLE = 0.45; // 45% average compressor runtime

/**
 * Indian DISCOM tiered tariff estimator (INR).
 */
export function calculateIndianElectricityBill(monthlyKwh) {
  let bill = 0;
  let remaining = Math.max(0, Number(monthlyKwh) || 0);

  const slab1 = Math.min(remaining, 100);
  bill += slab1 * 4.5;
  remaining -= slab1;

  if (remaining > 0) {
    const slab2 = Math.min(remaining, 200);
    bill += slab2 * 6.5;
    remaining -= slab2;
  }

  if (remaining > 0) {
    const slab3 = Math.min(remaining, 200);
    bill += slab3 * 8.0;
    remaining -= slab3;
  }

  if (remaining > 0) {
    bill += remaining * 9.5;
  }

  // Add fixed meter charges (~₹120)
  bill += 120;
  return Math.round(bill);
}

/**
 * Effective daily kWh for a single appliance, including AC temperature
 * adjustment (6% per °C relative to 24°C) and refrigerator duty cycle (45%).
 */
export function calculateApplianceDailyKwh(app) {
  if (!app) return 0;
  let effectivePower = Number(app.powerW) || 0;
  if (app.id === 'ac' && app.acTemp) {
    const tempDiff = 24 - Number(app.acTemp);
    effectivePower = effectivePower * (1 + tempDiff * 0.06);
  }
  const dutyCycle = app.id === 'fridge' ? FRIDGE_DUTY_CYCLE : 1.0;
  const qty = Math.max(0, Number(app.qty) || 0);
  const hours = Math.max(0, Number(app.hoursPerDay) || 0);
  return (effectivePower * qty * hours * dutyCycle) / 1000;
}

export function calculateApplianceMonthlyKwh(app) {
  return Math.round(calculateApplianceDailyKwh(app) * 30);
}

/**
 * Compute monthly electricity, bill, solar offset, and carbon metrics using
 * authoritative backend emission factors (`electricity_grid` and `electricity_solar`).
 * Returns `null` for carbon fields when a required backend factor is missing.
 */
export function calculateEnergySimulation({
  appliances = [],
  solarCapacityKw = 0,
  gridFactor = null,
  solarFactor = null,
}) {
  const totalDailyKwh = appliances.reduce((sum, app) => sum + calculateApplianceDailyKwh(app), 0);
  const monthlyGrossKwh = Math.round(totalDailyKwh * 30);
  const normalizedSolarKw = Math.max(0, Number(solarCapacityKw) || 0);
  const monthlySolarGenerationKwh = Math.round(normalizedSolarKw * SOLAR_KWH_PER_KW_MONTH);
  const netGridKwh = Math.max(0, monthlyGrossKwh - monthlySolarGenerationKwh);
  const solarUsedKwh = Math.min(monthlyGrossKwh, monthlySolarGenerationKwh);

  const hasGridFactor = typeof gridFactor === 'number' && Number.isFinite(gridFactor) && gridFactor >= 0;
  const hasSolarFactor = typeof solarFactor === 'number' && Number.isFinite(solarFactor) && solarFactor >= 0;

  // All-grid baseline emissions
  const grossCarbonKg = hasGridFactor
    ? Number((monthlyGrossKwh * gridFactor).toFixed(2))
    : null;

  // Actual blended footprint: remaining grid kWh + self-generated solar kWh used
  let netCarbonKg = null;
  if (hasGridFactor && (solarUsedKwh === 0 || hasSolarFactor)) {
    const gridPart = netGridKwh * gridFactor;
    const solarPart = solarUsedKwh > 0 ? solarUsedKwh * solarFactor : 0;
    netCarbonKg = Number((gridPart + solarPart).toFixed(2));
  }

  const carbonAvoidedKg =
    grossCarbonKg != null && netCarbonKg != null
      ? Number(Math.max(0, grossCarbonKg - netCarbonKg).toFixed(2))
      : null;

  const grossBillInr = calculateIndianElectricityBill(monthlyGrossKwh);
  const netBillInr = calculateIndianElectricityBill(netGridKwh);
  const monthlySavingsInr = Math.max(0, grossBillInr - netBillInr);

  let solarSubsidyInr = 0;
  if (normalizedSolarKw === 1) solarSubsidyInr = 30000;
  else if (normalizedSolarKw === 2) solarSubsidyInr = 60000;
  else if (normalizedSolarKw >= 3) solarSubsidyInr = 78000;

  return {
    dailyKwh: totalDailyKwh.toFixed(1),
    monthlyGrossKwh,
    monthlySolarGenerationKwh,
    netGridKwh,
    solarUsedKwh,
    grossCarbonKg,
    netCarbonKg,
    carbonAvoidedKg,
    grossBillInr,
    netBillInr,
    monthlySavingsInr,
    solarSubsidyInr,
    isNetZero: netGridKwh === 0 && monthlyGrossKwh > 0,
  };
}

/**
 * Build backend electricity log payloads that accurately separate net grid
 * consumption (`electricity_grid`) from self-generated solar (`electricity_solar`).
 */
export function buildEnergyLogPayloads({
  netGridKwh = 0,
  solarUsedKwh = 0,
  applianceCount = 0,
  solarCapacityKw = 0,
  logDate,
}) {
  const payloads = [];
  const dateStr = logDate || new Date().toISOString().split('T')[0];

  if (netGridKwh > 0) {
    payloads.push({
      energySource: 'electricity_grid',
      kwhConsumed: netGridKwh,
      unit: 'kWh',
      logDate: dateStr,
      notes: `Smart Home Simulator — Grid (${applianceCount} appliances, ${solarCapacityKw}kW Solar offset)`,
    });
  }

  if (solarUsedKwh > 0) {
    payloads.push({
      energySource: 'electricity_solar',
      kwhConsumed: solarUsedKwh,
      unit: 'kWh',
      logDate: dateStr,
      notes: `Smart Home Simulator — Rooftop Solar (${solarCapacityKw}kW PV self-generation)`,
    });
  }

  return payloads;
}
