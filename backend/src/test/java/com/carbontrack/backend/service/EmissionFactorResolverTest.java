package com.carbontrack.backend.service;

import com.carbontrack.backend.entity.EmissionFactor;
import com.carbontrack.backend.repository.EmissionFactorRepository;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EmissionFactorResolverTest {

    private EmissionFactor ef(String type, String unit, double val) {
        return new EmissionFactor(1L, type, unit, val, "DEFRA", LocalDate.of(2026, 1, 1));
    }

    @Test
    void resolvesCaseInsensitiveDirectMatchAndZeroFactor() {
        EmissionFactorRepository repo = mock(EmissionFactorRepository.class);
        when(repo.findFirstByActivityTypeIgnoreCaseAndUnitIgnoreCaseOrderByEffectiveDateDesc("electricity_grid", "kwh"))
                .thenReturn(Optional.of(ef("electricity_grid", "kWh", 0.233)));
        when(repo.findFirstByActivityTypeIgnoreCaseAndUnitIgnoreCaseOrderByEffectiveDateDesc("bike", "km"))
                .thenReturn(Optional.of(ef("bike", "km", 0.0)));

        assertEquals(0.233, EmissionFactorResolver.resolveFactor(repo, "ELECTRICITY_GRID", "kwh"), 0.0001);
        assertEquals(0.0, EmissionFactorResolver.resolveFactor(repo, "bike", "km"), 0.0001);
    }

    @Test
    void resolvesSameDimensionAliasesWithoutChangingValue() {
        EmissionFactorRepository repo = mock(EmissionFactorRepository.class);
        when(repo.findFirstByActivityTypeIgnoreCaseAndUnitIgnoreCaseOrderByEffectiveDateDesc("dairy", "litres"))
                .thenReturn(Optional.of(ef("dairy", "litres", 3.2)));
        when(repo.findFirstByActivityTypeIgnoreCaseAndUnitIgnoreCaseOrderByEffectiveDateDesc("natural_gas", "m³"))
                .thenReturn(Optional.of(ef("natural_gas", "m³", 2.2)));

        assertEquals(3.2, EmissionFactorResolver.resolveFactor(repo, "dairy", "L"), 0.0001);
        assertEquals(3.2, EmissionFactorResolver.resolveFactor(repo, "dairy", "liters"), 0.0001);
        assertEquals(2.2, EmissionFactorResolver.resolveFactor(repo, "natural_gas", "m3"), 0.0001);
    }

    @Test
    void convertsExactPhysicalUnitsOnly() {
        EmissionFactorRepository repo = mock(EmissionFactorRepository.class);
        when(repo.findFirstByActivityTypeIgnoreCaseAndUnitIgnoreCaseOrderByEffectiveDateDesc("car_petrol", "km"))
                .thenReturn(Optional.of(ef("car_petrol", "km", 0.18)));
        when(repo.findFirstByActivityTypeIgnoreCaseAndUnitIgnoreCaseOrderByEffectiveDateDesc("electricity_grid", "kWh"))
                .thenReturn(Optional.of(ef("electricity_grid", "kWh", 0.233)));
        when(repo.findFirstByActivityTypeIgnoreCaseAndUnitIgnoreCaseOrderByEffectiveDateDesc("chicken", "kg"))
                .thenReturn(Optional.of(ef("chicken", "kg", 6.9)));

        assertEquals(0.18 * 1.609344, EmissionFactorResolver.resolveFactor(repo, "car_petrol", "miles"), 0.0001);
        assertEquals(233.0, EmissionFactorResolver.resolveFactor(repo, "electricity_grid", "MWh"), 0.0001);
        assertEquals(0.0069, EmissionFactorResolver.resolveFactor(repo, "chicken", "g"), 0.000001);
    }

    @Test
    void rejectsMissingBlankAndNegativeFactors() {
        EmissionFactorRepository repo = mock(EmissionFactorRepository.class);
        when(repo.findFirstByActivityTypeIgnoreCaseAndUnitIgnoreCaseOrderByEffectiveDateDesc("bad_factor", "km"))
                .thenReturn(Optional.of(ef("bad_factor", "km", -0.5)));

        assertThrows(IllegalArgumentException.class, () -> EmissionFactorResolver.resolveFactor(repo, "", "km"));
        assertThrows(IllegalArgumentException.class, () -> EmissionFactorResolver.resolveFactor(repo, "bike", " "));
        assertThrows(IllegalArgumentException.class, () -> EmissionFactorResolver.resolveFactor(repo, "unknown_mode", "km"));
        assertThrows(IllegalArgumentException.class, () -> EmissionFactorResolver.resolveFactor(repo, "bad_factor", "km"));
    }

    @Test
    void v4V5AndV24MigrationsSeedBikeZeroFactorIdempotently() throws Exception {
        String url = "jdbc:h2:mem:v24_factor_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        org.springframework.jdbc.datasource.SimpleDriverDataSource ds =
                new org.springframework.jdbc.datasource.SimpleDriverDataSource(new org.h2.Driver(), url, "sa", "");
        try (Connection conn = DriverManager.getConnection(url, "sa", "")) {
            conn.createStatement().execute("""
                CREATE TABLE IF NOT EXISTS emission_factors (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    activity_type VARCHAR(50) NOT NULL,
                    unit VARCHAR(10) NOT NULL,
                    kg_co2e_per_unit DECIMAL(10, 4) NOT NULL,
                    source VARCHAR(100),
                    effective_date DATE NOT NULL
                )
            """);
            ResourceDatabasePopulator populator = new ResourceDatabasePopulator(
                    new ClassPathResource("db/migration/V4__seed_emission_factors.sql"),
                    new ClassPathResource("db/migration/V5__seed_all_frontend_emission_factors.sql"),
                    new ClassPathResource("db/migration/V24__add_bike_emission_factors.sql"),
                    new ClassPathResource("db/migration/V24__add_bike_emission_factors.sql")
            );
            populator.setSqlScriptEncoding("UTF-8");
            populator.execute(ds);

            try (ResultSet rs = conn.createStatement().executeQuery(
                    "SELECT COUNT(*), MIN(kg_co2e_per_unit), MAX(kg_co2e_per_unit) FROM emission_factors WHERE LOWER(activity_type) = 'bike'")) {
                assertTrue(rs.next());
                assertEquals(2, rs.getInt(1)); // km + miles, no duplicates after re-run
                assertEquals(0.0, rs.getDouble(2), 0.0001);
                assertEquals(0.0, rs.getDouble(3), 0.0001);
            }
        }
    }
}
