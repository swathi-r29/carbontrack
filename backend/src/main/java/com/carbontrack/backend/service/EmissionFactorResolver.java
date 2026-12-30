package com.carbontrack.backend.service;

import com.carbontrack.backend.entity.EmissionFactor;
import com.carbontrack.backend.repository.EmissionFactorRepository;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Centralised emission-factor resolver used by activity logging and the
 * organisation portal.
 *
 * Rules:
 * - Never falls back to an arbitrary constant (such as 1.0 kg CO2e/unit).
 * - Never falls back across incompatible units (e.g. km vs servings).
 * - Supports case-insensitive lookup, singular/plural unit aliases within the
 *   same dimension, and exact physical unit conversions only.
 */
public final class EmissionFactorResolver {

    public static final double KM_PER_MILE = 1.609344;

    private static final Map<String, List<String>> UNIT_ALIASES = Map.ofEntries(
            Map.entry("km", List.of("km")),
            Map.entry("mile", List.of("miles")),
            Map.entry("miles", List.of("miles", "mile")),
            Map.entry("kwh", List.of("kWh", "kwh")),
            Map.entry("l", List.of("litres", "liters", "l")),
            Map.entry("liter", List.of("litres", "liters", "l")),
            Map.entry("liters", List.of("litres", "l")),
            Map.entry("litre", List.of("litres", "liters", "l")),
            Map.entry("litres", List.of("liters", "l")),
            Map.entry("serving", List.of("servings", "serving")),
            Map.entry("servings", List.of("serving")),
            Map.entry("item", List.of("items", "item")),
            Map.entry("items", List.of("item")),
            Map.entry("cup", List.of("cups", "cup")),
            Map.entry("cups", List.of("cup")),
            Map.entry("m3", List.of("m³")),
            Map.entry("m³", List.of("m3"))
    );

    private record ConversionRule(String targetUnit, double multiplier) {}

    private static final Map<String, List<ConversionRule>> EXACT_CONVERSIONS = Map.ofEntries(
            Map.entry("miles", List.of(new ConversionRule("km", KM_PER_MILE))),
            Map.entry("mile", List.of(new ConversionRule("km", KM_PER_MILE))),
            Map.entry("km", List.of(new ConversionRule("miles", 1.0 / KM_PER_MILE))),
            Map.entry("mwh", List.of(new ConversionRule("kWh", 1000.0))),
            Map.entry("g", List.of(new ConversionRule("kg", 0.001))),
            Map.entry("kg", List.of(new ConversionRule("g", 1000.0))),
            Map.entry("ml", List.of(new ConversionRule("litres", 0.001), new ConversionRule("liters", 0.001)))
    );

    private EmissionFactorResolver() {}

    public static double resolveFactor(
            EmissionFactorRepository repository,
            String activityType,
            String unit) {
        if (activityType == null || activityType.isBlank()) {
            throw new IllegalArgumentException("Activity type is required");
        }
        if (unit == null || unit.isBlank()) {
            throw new IllegalArgumentException("Unit is required");
        }

        String normalizedType = activityType.trim().toLowerCase(Locale.ROOT);
        String trimmedUnit = unit.trim();
        String lowerUnit = trimmedUnit.toLowerCase(Locale.ROOT);

        // 1. Direct case-insensitive match on (activityType, unit)
        Optional<EmissionFactor> direct = repository
                .findFirstByActivityTypeIgnoreCaseAndUnitIgnoreCaseOrderByEffectiveDateDesc(normalizedType, trimmedUnit);
        if (direct.isPresent()) {
            return validatedFactorValue(direct.get(), normalizedType, trimmedUnit);
        }

        // 2. Same-dimension unit aliases (multiplier = 1.0)
        for (String alias : UNIT_ALIASES.getOrDefault(lowerUnit, List.of())) {
            Optional<EmissionFactor> aliased = repository
                    .findFirstByActivityTypeIgnoreCaseAndUnitIgnoreCaseOrderByEffectiveDateDesc(normalizedType, alias);
            if (aliased.isPresent()) {
                return validatedFactorValue(aliased.get(), normalizedType, trimmedUnit);
            }
        }

        // 3. Exact physical unit conversions only
        for (ConversionRule rule : EXACT_CONVERSIONS.getOrDefault(lowerUnit, List.of())) {
            Optional<EmissionFactor> base = repository
                    .findFirstByActivityTypeIgnoreCaseAndUnitIgnoreCaseOrderByEffectiveDateDesc(normalizedType, rule.targetUnit());
            if (base.isPresent()) {
                return validatedFactorValue(base.get(), normalizedType, trimmedUnit) * rule.multiplier();
            }
        }

        throw new IllegalArgumentException(
                "No emission factor configured for activity '" + normalizedType + "' with unit '" + trimmedUnit + "'");
    }

    private static double validatedFactorValue(EmissionFactor factor, String type, String unit) {
        Double value = factor.getKgCo2ePerUnit();
        if (value == null || !Double.isFinite(value) || value < 0.0) {
            throw new IllegalArgumentException(
                    "Invalid emission factor configured for activity '" + type + "' with unit '" + unit + "'");
        }
        return value;
    }
}
