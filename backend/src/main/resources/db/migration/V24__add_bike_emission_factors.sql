-- V24: Add zero direct-tailpipe emission factors for human-powered cycling (bike).
-- Idempotent across MySQL/TiDB and H2.

INSERT INTO emission_factors (activity_type, unit, kg_co2e_per_unit, source, effective_date)
SELECT 'bike', 'km', 0.0000, 'Direct tailpipe (human-powered)', '2026-01-01'
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM emission_factors
    WHERE LOWER(activity_type) = 'bike' AND LOWER(unit) = 'km'
);

INSERT INTO emission_factors (activity_type, unit, kg_co2e_per_unit, source, effective_date)
SELECT 'bike', 'miles', 0.0000, 'Direct tailpipe (human-powered)', '2026-01-01'
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM emission_factors
    WHERE LOWER(activity_type) = 'bike' AND LOWER(unit) = 'miles'
);
