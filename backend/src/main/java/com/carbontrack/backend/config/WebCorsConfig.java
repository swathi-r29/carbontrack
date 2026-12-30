package com.carbontrack.backend.config;

import com.carbontrack.backend.security.GlobalCorsFilter;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebCorsConfig implements WebMvcConfigurer {

    private final GlobalCorsFilter globalCorsFilter;

    public WebCorsConfig(GlobalCorsFilter globalCorsFilter) {
        this.globalCorsFilter = globalCorsFilter;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins(globalCorsFilter.getAllowedOriginsList().toArray(new String[0]))
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders(GlobalCorsFilter.ALLOWED_HEADERS.toArray(new String[0]))
                .exposedHeaders("Authorization")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
