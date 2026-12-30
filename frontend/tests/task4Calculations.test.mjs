import test from 'node:test';
import assert from 'node:assert/strict';
import { lookupEmissionFactor, KM_PER_MILE } from '../src/utils/emissionFactorHelpers.js';
import {
  calculateApplianceMonthlyKwh,
  calculateEnergySimulation,
  buildEnergyLogPayloads,
} from '../src/utils/energyCalculations.js';
import {
  calcHaversineKm,
  calculateRouteModes,
  buildRouteLogPayload,
  ANNUAL_COMMUTE_TRIPS,
} from '../src/utils/routeCalculations.js';

const SAMPLE_CATALOG = [
  { activityType: 'electricity_grid', unit: 'kWh', kgCo2ePerUnit: 0.233, source: 'DEFRA', effectiveDate: '2026-01-01' },
  { activityType: 'electricity_solar', unit: 'kWh', kgCo2ePerUnit: 0.041, source: 'DEFRA', effectiveDate: '2026-01-01' },
  { activityType: 'car_petrol', unit: 'km', kgCo2ePerUnit: 0.18, source: 'DEFRA', effectiveDate: '2026-01-01' },
  { activityType: 'car_petrol', unit: 'km', kgCo2ePerUnit: 0.21, source: 'OLD', effectiveDate: '2024-01-01' },
  { activityType: 'bus', unit: 'km', kgCo2ePerUnit: 0.089, source: 'DEFRA', effectiveDate: '2026-01-01' },
  { activityType: 'bike', unit: 'km', kgCo2ePerUnit: 0.0, source: 'Direct tailpipe', effectiveDate: '2026-01-01' },
  { activityType: 'dairy', unit: 'litres', kgCo2ePerUnit: 3.2, source: 'FAO', effectiveDate: '2026-01-01' },
];

test('lookupEmissionFactor picks latest effective date, respects zero, converts exact units, and never falls back to 1.0', () => {
  const car = lookupEmissionFactor(SAMPLE_CATALOG, 'CAR_PETROL', 'km');
  assert.equal(car.factor, 0.18);
  assert.equal(car.source, 'DEFRA');
  assert.equal(car.converted, false);

  const bike = lookupEmissionFactor(SAMPLE_CATALOG, 'bike', 'km');
  assert.equal(bike.factor, 0.0);

  const carMiles = lookupEmissionFactor(SAMPLE_CATALOG, 'car_petrol', 'miles');
  assert.ok(Math.abs(carMiles.factor - 0.18 * KM_PER_MILE) < 1e-6);
  assert.equal(carMiles.converted, true);

  const gridMwh = lookupEmissionFactor(SAMPLE_CATALOG, 'electricity_grid', 'MWh');
  assert.ok(Math.abs(gridMwh.factor - 233.0) < 1e-6);

  const dairyL = lookupEmissionFactor(SAMPLE_CATALOG, 'dairy', 'L');
  assert.equal(dairyL.factor, 3.2);

  // Unknown activity or incompatible unit must return null, never 1.0
  assert.equal(lookupEmissionFactor(SAMPLE_CATALOG, 'spaceshuttle', 'km'), null);
  assert.equal(lookupEmissionFactor(SAMPLE_CATALOG, 'dairy', 'km'), null);
});

test('calculateEnergySimulation computes blended solar/grid emissions, AC temp consistency, and missing-factor nulls', () => {
  const ac24 = { id: 'ac', powerW: 1000, qty: 1, hoursPerDay: 10, acTemp: 24 };
  const ac22 = { id: 'ac', powerW: 1000, qty: 1, hoursPerDay: 10, acTemp: 22 };
  assert.equal(calculateApplianceMonthlyKwh(ac24), 300);
  // 2 deg below 24 => +12% power => 336 kWh/mo
  assert.equal(calculateApplianceMonthlyKwh(ac22), 336);

  // Grid-only (300 kWh * 0.233 = 69.90 kg CO2e)
  const gridOnly = calculateEnergySimulation({
    appliances: [ac24],
    solarCapacityKw: 0,
    gridFactor: 0.233,
    solarFactor: 0.041,
  });
  assert.equal(gridOnly.monthlyGrossKwh, 300);
  assert.equal(gridOnly.netGridKwh, 300);
  assert.equal(gridOnly.solarUsedKwh, 0);
  assert.equal(gridOnly.grossCarbonKg, 69.9);
  assert.equal(gridOnly.netCarbonKg, 69.9);
  assert.equal(gridOnly.carbonAvoidedKg, 0);
  assert.equal(gridOnly.isNetZero, false);

  // Partial solar (1 kW = 120 kWh solar, 180 kWh grid)
  const partial = calculateEnergySimulation({
    appliances: [ac24],
    solarCapacityKw: 1,
    gridFactor: 0.233,
    solarFactor: 0.041,
  });
  assert.equal(partial.netGridKwh, 180);
  assert.equal(partial.solarUsedKwh, 120);
  // 180*0.233 + 120*0.041 = 41.94 + 4.92 = 46.86
  assert.equal(partial.netCarbonKg, 46.86);
  assert.equal(partial.carbonAvoidedKg, 23.04);

  // Surplus solar (3 kW = 360 kWh gen >= 300 kWh gross -> clamps solarUsedKwh to 300)
  const netZero = calculateEnergySimulation({
    appliances: [ac24],
    solarCapacityKw: 3,
    gridFactor: 0.233,
    solarFactor: 0.041,
  });
  assert.equal(netZero.isNetZero, true);
  assert.equal(netZero.netGridKwh, 0);
  assert.equal(netZero.solarUsedKwh, 300);
  assert.equal(netZero.netCarbonKg, 12.3);
  assert.equal(netZero.carbonAvoidedKg, 57.6);

  // Missing factor must return null carbon values
  const missing = calculateEnergySimulation({
    appliances: [ac24],
    solarCapacityKw: 1,
    gridFactor: null,
    solarFactor: 0.041,
  });
  assert.equal(missing.grossCarbonKg, null);
  assert.equal(missing.netCarbonKg, null);
  assert.equal(missing.carbonAvoidedKg, null);
});

test('buildEnergyLogPayloads separates grid and solar using canonical V5 keys', () => {
  const gridOnly = buildEnergyLogPayloads({ netGridKwh: 300, solarUsedKwh: 0, logDate: '2026-12-30' });
  assert.equal(gridOnly.length, 1);
  assert.equal(gridOnly[0].energySource, 'electricity_grid');
  assert.equal(gridOnly[0].kwhConsumed, 300);

  const hybrid = buildEnergyLogPayloads({ netGridKwh: 180, solarUsedKwh: 120, logDate: '2026-12-30' });
  assert.equal(hybrid.length, 2);
  assert.deepEqual(
    hybrid.map((p) => [p.energySource, p.kwhConsumed]),
    [['electricity_grid', 180], ['electricity_solar', 120]]
  );

  const netZero = buildEnergyLogPayloads({ netGridKwh: 0, solarUsedKwh: 300, logDate: '2026-12-30' });
  assert.equal(netZero.length, 1);
  assert.equal(netZero[0].energySource, 'electricity_solar');
  assert.equal(netZero[0].kwhConsumed, 300);
});

test('calculateRouteModes and buildRouteLogPayload handle carpool sharing, transit, bike, and missing factors', () => {
  // Chennai -> Bengaluru geodesic ~290 km
  assert.equal(calcHaversineKm(13.0827, 80.2707, 12.9716, 77.5946), 290);

  const modes = [
    { id: 'bike', backendMode: 'bike', title: 'Bike' },
    { id: 'car_petrol', backendMode: 'car_petrol', title: 'Petrol Car' },
    { id: 'bus', backendMode: 'bus', title: 'Bus' },
    { id: 'flight_short', backendMode: 'flight_short', title: 'Flight' },
  ];
  const factorMap = {
    bike: lookupEmissionFactor(SAMPLE_CATALOG, 'bike', 'km'),
    car_petrol: lookupEmissionFactor(SAMPLE_CATALOG, 'car_petrol', 'km'),
    bus: lookupEmissionFactor(SAMPLE_CATALOG, 'bus', 'km'),
    flight_short: lookupEmissionFactor(SAMPLE_CATALOG, 'flight_short', 'km'), // missing -> null
  };

  const result = calculateRouteModes({ modes, factorMap, distanceKm: 100, passengers: 4, frequency: 'weekly' });
  const bike = result.modes.find((m) => m.id === 'bike');
  const car = result.modes.find((m) => m.id === 'car_petrol');
  const bus = result.modes.find((m) => m.id === 'bus');
  const flight = result.modes.find((m) => m.id === 'flight_short');

  assert.equal(bike.perTripEmissions, 0);
  assert.ok(Math.abs(car.perTripEmissions - 4.5) < 1e-6); // 100 * 0.18 / 4
  assert.ok(Math.abs(car.totalPeriodEmissions - 4.5 * ANNUAL_COMMUTE_TRIPS) < 1e-6);
  assert.ok(Math.abs(bus.perTripEmissions - 8.9) < 1e-6); // NOT divided by 4
  assert.equal(flight.perTripEmissions, null);

  const carPayload = buildRouteLogPayload({ mode: car, distanceKm: 100, passengers: 4, originText: 'A', destText: 'B', logDate: '2026-12-30' });
  assert.equal(carPayload.passengers, 4);
  const busPayload = buildRouteLogPayload({ mode: bus, distanceKm: 100, passengers: 4, originText: 'A', destText: 'B', logDate: '2026-12-30' });
  assert.equal(busPayload.passengers, undefined);
});
