package com.carbontrack.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class InitializersAndProdConfigTest {

    @Test
    void initializersRequireExplicitOptInFlags() {
        ConditionalOnProperty adminCond = DevelopmentAdminInitializer.class.getAnnotation(ConditionalOnProperty.class);
        assertNotNull(adminCond);
        assertEquals("carbontrack.bootstrap.admin-enabled", adminCond.name()[0]);
        assertEquals("true", adminCond.havingValue());
        assertFalse(adminCond.matchIfMissing());

        ConditionalOnProperty demoCond = DevelopmentDemoDataInitializer.class.getAnnotation(ConditionalOnProperty.class);
        assertNotNull(demoCond);
        assertEquals("carbontrack.demo.enabled", demoCond.name()[0]);
        assertEquals("true", demoCond.havingValue());
        assertFalse(demoCond.matchIfMissing());
    }

    @Test
    void demoInitializerFailsFastIfPasswordMissing() {
        DevelopmentDemoDataInitializer init = new DevelopmentDemoDataInitializer(
                mock(), mock(), mock(), mock(), mock(), mock(), mock(), mock(), mock());
        ReflectionTestUtils.setField(init, "configuredPassword", "");
        assertThrows(IllegalStateException.class, () -> init.run(null));
    }

    @Test
    void productionValidatorRejectsMissingWeakOrH2Configuration() {
        ProductionConfigValidator validator = new ProductionConfigValidator();
        String strongSecret = "x9K2mP7qR4tV8wZ1bN5dF6hJ0lC3sA9e";

        assertThrows(IllegalStateException.class, () -> validator.validate("", "jdbc:mysql://host:4000/db", "u", "p"));
        assertThrows(IllegalStateException.class, () -> validator.validate("short", "jdbc:mysql://host:4000/db", "u", "p"));
        assertThrows(IllegalStateException.class, () -> validator.validate("dev-placeholder-01234567890123456789", "jdbc:mysql://host:4000/db", "u", "p"));
        assertThrows(IllegalStateException.class, () -> validator.validate(strongSecret, "jdbc:h2:file:./h2db/prod", "sa", "p"));
        assertThrows(IllegalStateException.class, () -> validator.validate(strongSecret, "", "u", "p"));
        assertThrows(IllegalStateException.class, () -> validator.validate(strongSecret, "jdbc:mysql://host:4000/db", "", "p"));
        assertThrows(IllegalStateException.class, () -> validator.validate(strongSecret, "jdbc:mysql://host:4000/db", "u", ""));

        assertDoesNotThrow(() -> validator.validate(strongSecret, "jdbc:mysql://gateway01.tidbcloud.com:4000/test?sslMode=VERIFY_IDENTITY", "user", "pass"));
    }
}
