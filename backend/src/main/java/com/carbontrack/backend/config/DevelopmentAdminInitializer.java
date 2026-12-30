package com.carbontrack.backend.config;

import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Optional first-admin bootstrap initializer.
 * Disabled by default outside dev; requires explicit carbontrack.bootstrap.admin-enabled=true
 * (CARBONTRACK_ADMIN_ENABLED=true) along with CARBONTRACK_ADMIN_EMAIL and CARBONTRACK_ADMIN_PASSWORD.
 */
@Component
@Profile("!test")
@ConditionalOnProperty(name = "carbontrack.bootstrap.admin-enabled", havingValue = "true", matchIfMissing = false)
public class DevelopmentAdminInitializer implements ApplicationRunner {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${carbontrack.bootstrap.admin-email:}")
    private String adminEmail;

    @Value("${carbontrack.bootstrap.admin-password:}")
    private String adminPassword;

    public DevelopmentAdminInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (adminEmail == null || adminEmail.isBlank() || adminPassword == null || adminPassword.isBlank()) {
            return;
        }
        if (adminPassword.length() < 12) {
            throw new IllegalStateException("CARBONTRACK_ADMIN_PASSWORD must contain at least 12 characters");
        }
        User admin = userRepository.findByEmailIgnoreCaseOrUsernameIgnoreCase(adminEmail.trim(), adminEmail.trim()).orElseGet(User::new);
        if (admin.getId() == null) {
            admin.setEmail(adminEmail.trim().toLowerCase());
            admin.setUsername(uniqueUsername("system_admin"));
            admin.setPasswordHash(passwordEncoder.encode(adminPassword));
            admin.setRole("ADMIN");
            admin.setStatus("ACTIVE");
            userRepository.save(admin);
        }
    }

    private String uniqueUsername(String base) {
        String candidate = base;
        int suffix = 1;
        while (userRepository.findByUsername(candidate).isPresent()) {
            candidate = base + "_" + suffix++;
        }
        return candidate;
    }
}
