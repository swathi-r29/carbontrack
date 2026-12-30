import test from 'node:test';
import assert from 'node:assert/strict';
import {
  resolveTipKey,
  getLocalizedTip,
  dedupeRecommendations,
  getRecommendationMeta,
} from '../src/utils/recommendationHelpers.js';

const mockTranslator = (dict) => (key, opts = {}) => {
  if (Object.prototype.hasOwnProperty.call(dict, key)) return dict[key];
  return opts.defaultValue !== undefined ? opts.defaultValue : key;
};

test('getLocalizedTip preserves live GEMINI tips and never overwrites with static translations', () => {
  const t = mockTranslator({
    'recommendationsPage.activityTips.petrol': 'STATIC PETROL COPY',
    'recommendationsPage.activityTips.energy': 'STATIC ENERGY COPY',
  });

  const liveTip = 'Switch your Tuesday commute to metro to save ~4.2 kg CO2e this week.';
  assert.equal(
    getLocalizedTip({ activityType: 'car_petrol', tip: liveTip, source: 'GEMINI', language: 'en' }, t),
    liveTip
  );

  // Tamil Gemini response preserved verbatim too
  const tamilLiveTip = 'வாரத்திற்கு இருமுறை பொதுப் போக்குவரத்தைப் பயன்படுத்துங்கள்.';
  assert.equal(
    getLocalizedTip({ activityType: 'electricity_grid', tip: tamilLiveTip, source: 'GEMINI', language: 'ta' }, t),
    tamilLiveTip
  );
});

test('getLocalizedTip uses static localized copy on FALLBACK, EMPTY_HISTORY, or blank tip', () => {
  const t = mockTranslator({
    'recommendationsPage.activityTips.petrol': 'தமிழ் பெட்ரோல் குறிப்பு',
    'recommendationsPage.activityTips.energy': 'ऊर्जा सुझाव',
    'recommendationsPage.activityTips.general': 'General translated tip',
  });

  assert.equal(
    getLocalizedTip({ activityType: 'car_petrol', tip: 'English fallback', source: 'FALLBACK' }, t),
    'தமிழ் பெட்ரோல் குறிப்பு'
  );
  assert.equal(
    getLocalizedTip({ activityType: 'electricity_grid', tip: '', source: 'GEMINI' }, t),
    'ऊर्जा सुझाव'
  );
  assert.equal(
    getLocalizedTip(
      { activityType: 'general', tip: 'Start logging your activities!', source: 'EMPTY_HISTORY' },
      t
    ),
    'Start logging your activities!'
  );
});

test('getLocalizedTip preserves legacy non-blank tips when source is absent', () => {
  const t = mockTranslator({
    'recommendationsPage.activityTips.petrol': 'STATIC PETROL COPY',
  });
  assert.equal(
    getLocalizedTip({ activityType: 'car_petrol', tip: 'Legacy AI tip' }, t),
    'Legacy AI tip'
  );
  assert.equal(
    getLocalizedTip({ activityType: 'car_petrol', tip: '   ' }, t),
    'STATIC PETROL COPY'
  );
});

test('resolveTipKey, getRecommendationMeta, and dedupeRecommendations prevent stale duplicates', () => {
  const t = mockTranslator({
    'recommendationsPage.titles.transport': 'Transport',
    'recommendationsPage.titles.shopping': 'Shopping',
    'recommendationsPage.titles.diet': 'Diet',
    'recommendationsPage.titles.energy': 'Energy',
    'recommendationsPage.titles.publicTransit': 'Transit',
    'recommendationsPage.titles.eco': 'Eco',
  });

  assert.equal(resolveTipKey('car_petrol'), 'petrol');
  assert.equal(resolveTipKey('electricity_grid'), 'energy');
  assert.equal(resolveTipKey('smartphone'), 'shopping');
  assert.equal(getRecommendationMeta('flight_short', t).category, 'transport');
  assert.equal(getRecommendationMeta('laptop', t).category, 'shopping');

  const deduped = dedupeRecommendations([
    { activityType: 'Car_Petrol', tip: 'Drive less', emissions: 10 },
    { activityType: 'car_petrol', tip: 'Other tip', emissions: 8 },
    { activityType: 'bus', tip: 'drive less', emissions: 5 },
    { activityType: 'electricity_grid', tip: '', emissions: 7 },
    { activityType: 'natural_gas', tip: '', emissions: 4 },
  ]);
  assert.deepEqual(
    deduped.map((d) => d.activityType),
    ['Car_Petrol', 'electricity_grid', 'natural_gas']
  );
});
