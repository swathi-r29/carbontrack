package com.carbontrack.backend.controller;

import com.carbontrack.backend.entity.ActivityLog;
import com.carbontrack.backend.entity.Organisation;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.repository.ChallengeRepository;
import com.carbontrack.backend.repository.EmissionFactorRepository;
import com.carbontrack.backend.repository.GoalRepository;
import com.carbontrack.backend.repository.OrganisationRepository;
import com.carbontrack.backend.repository.UserRepository;
import com.carbontrack.backend.service.SecurityService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OrganisationPortalAnalyticsTest {

    private OrganisationPortalController buildController(
            SecurityService security,
            UserRepository users,
            ActivityLogRepository activities) {
        return new OrganisationPortalController(
                security,
                users,
                mock(OrganisationRepository.class),
                activities,
                mock(GoalRepository.class),
                mock(ChallengeRepository.class),
                mock(EmissionFactorRepository.class),
                mock(PasswordEncoder.class)
        );
    }

    private User makeUser(Long id, String username, String fullName, String role, String dept, Organisation org) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setFullName(fullName);
        u.setEmail(username + "@example.com");
        u.setRole(role);
        u.setStatus("ACTIVE");
        u.setDepartment(dept);
        u.setOrganisation(org);
        return u;
    }

    @Test
    @SuppressWarnings("unchecked")
    void emptyOrganisationReturnsZeroedKpisAndEmptyCharts() {
        Organisation org1 = new Organisation();
        org1.setId(1L);
        org1.setName("Org One");
        User admin = makeUser(1L, "org1_admin", "Admin One", "ORG_ADMIN", "Management", org1);

        SecurityService security = mock(SecurityService.class);
        UserRepository users = mock(UserRepository.class);
        ActivityLogRepository activities = mock(ActivityLogRepository.class);

        when(security.getCurrentUser()).thenReturn(admin);
        when(users.findByOrganisation_Id(1L)).thenReturn(List.of(admin));
        when(activities.findAll()).thenReturn(List.of());

        Map<String, Object> overview = buildController(security, users, activities).overview();
        Map<String, Object> kpis = (Map<String, Object>) overview.get("kpis");

        assertEquals(0, kpis.get("totalEmployees"));
        assertEquals(0.0, (Double) kpis.get("totalEmission"), 0.001);
        assertEquals(0.0, (Double) kpis.get("participationRate"), 0.001);
        assertEquals(0.0, (Double) kpis.get("monthlyReduction"), 0.001);
        assertTrue(((List<?>) overview.get("activityLogs")).isEmpty());
        assertTrue(((List<?>) overview.get("departmentComparison")).isEmpty());
        assertEquals(12, ((List<?>) overview.get("monthlyEmissions")).size());
        assertEquals(7, ((List<?>) overview.get("weeklyTrend")).size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void singleAndMultipleLogsRespectTenantIsolationAndExposeConsistentActivityFields() {
        Organisation org1 = new Organisation();
        org1.setId(1L);
        org1.setName("Org One");
        User admin1 = makeUser(1L, "org1_admin", "Admin One", "ORG_ADMIN", "Management", org1);
        User emp1 = makeUser(2L, "emp_one", "", "USER", "Engineering", org1);

        Organisation org2 = new Organisation();
        org2.setId(2L);
        org2.setName("Org Two");
        User emp2 = makeUser(3L, "emp_two", "Secret Org2 User", "USER", "Finance", org2);

        ActivityLog log1 = new ActivityLog();
        log1.setId(101L);
        log1.setUserId(2L);
        log1.setCategory("electricity");
        log1.setActivityType("electricity_grid");
        log1.setAmount(10.0);
        log1.setUnit("kWh");
        log1.setCalculatedEmissions(2.33);
        log1.setLogDate(LocalDate.now());

        ActivityLog log2 = new ActivityLog();
        log2.setId(102L);
        log2.setUserId(3L);
        log2.setCategory("transport");
        log2.setActivityType("car_petrol");
        log2.setAmount(100.0);
        log2.setUnit("km");
        log2.setCalculatedEmissions(18.0);
        log2.setLogDate(LocalDate.now());

        SecurityService security = mock(SecurityService.class);
        UserRepository users = mock(UserRepository.class);
        ActivityLogRepository activities = mock(ActivityLogRepository.class);

        when(security.getCurrentUser()).thenReturn(admin1);
        when(users.findByOrganisation_Id(1L)).thenReturn(List.of(admin1, emp1));
        when(activities.findAll()).thenReturn(List.of(log1, log2));

        Map<String, Object> overview = buildController(security, users, activities).overview();
        Map<String, Object> kpis = (Map<String, Object>) overview.get("kpis");
        List<Map<String, Object>> actRows = (List<Map<String, Object>>) overview.get("activityLogs");
        List<Map<String, Object>> deptRows = (List<Map<String, Object>>) overview.get("departmentComparison");

        // Org 2's 18.0 kg log must be strictly excluded
        assertEquals(1, kpis.get("totalEmployees"));
        assertEquals(2.33, (Double) kpis.get("totalEmission"), 0.001);
        assertEquals(100.0, (Double) kpis.get("participationRate"), 0.001);
        assertEquals(1, actRows.size());
        assertEquals(2L, actRows.get(0).get("employeeId"));
        assertEquals("emp_one", actRows.get(0).get("employee"));
        assertEquals(2.33, (Double) actRows.get(0).get("emission"), 0.001);
        assertEquals("PENDING", actRows.get(0).get("verificationStatus"));
        assertEquals(1, deptRows.size());
        assertEquals("Engineering", deptRows.get(0).get("department"));
        assertEquals(2.33, (Double) deptRows.get(0).get("emissions"), 0.001);
    }
}
