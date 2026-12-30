package com.carbontrack.backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;

/**
 * Fails production startup safely if mandatory secrets or database settings are missing
 * or obviously weak. Never logs or embeds secret values (compares known legacy defaults by SHA-256).
 */
@Component
@Profile("prod")
public class ProductionConfigValidator implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(ProductionConfigValidator.class);

    // SHA-256 digest of the previously committed render.yaml default JWT secret
    private static final Set<String> LEGACY_COMMITTED_JWT_SHA256 = Set.of(
            "4fcea2046dffd5f1c7afccf9e7b3354515f4c8035d55b99c4e97ce3fce273bba"
    );

    @Value("${jwt.secret:}")
    private String jwtSecret;

    @Value("${spring.datasource.url:}")
    private String datasourceUrl;

    @Value("${spring.datasource.username:}")
    private String datasourceUsername;

    @Value("${spring.datasource.password:}")
    private String datasourcePassword;

    @Override
    public void afterPropertiesSet() {
        validate(jwtSecret, datasourceUrl, datasourceUsername, datasourcePassword);
    }

    void validate(String jwt, String dbUrl, String dbUser, String dbPass) {
        if (jwt == null || jwt.isBlank() || jwt.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("Production requires JWT_SECRET with at least 32 bytes (256 bits).");
        }
        String lowerJwt = jwt.toLowerCase();
        if (lowerJwt.contains("placeholder") || lowerJwt.contains("dev-placeholder") || lowerJwt.contains("change-me")) {
            throw new IllegalStateException("Production JWT_SECRET cannot use a development placeholder value.");
        }
        if (dbUrl == null || dbUrl.isBlank()) {
            throw new IllegalStateException("Production requires DB_URL or DATABASE_URL to be configured.");
        }
        if (dbUrl.toLowerCase().startsWith("jdbc:h2:")) {
            throw new IllegalStateException("Production cannot fall back to an ephemeral H2 datasource URL.");
        }
        if (dbUser == null || dbUser.isBlank()) {
            throw new IllegalStateException("Production requires DB_USERNAME to be configured.");
        }
        if (dbPass == null || dbPass.isBlank()) {
            throw new IllegalStateException("Production requires DB_PASSWORD to be configured.");
        }
        if (LEGACY_COMMITTED_JWT_SHA256.contains(sha256Hex(jwt))) {
            log.warn("SECURITY WARNING: JWT_SECRET matches a previously committed repository default. Rotate JWT_SECRET in your hosting dashboard immediately.");
        }
        log.info("Production required configuration validated (values redacted).");
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
