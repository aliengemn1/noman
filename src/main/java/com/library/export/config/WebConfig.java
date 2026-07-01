package com.library.export.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Allow the static pages to call the API cross-origin. Normally Apache proxies
 * /api so calls are same-origin and CORS is irrelevant -- but this lets the
 * page also hit the backend directly on :8080 as a fallback if the proxy is
 * not configured. Open policy is fine on an internal-only server.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        // Restrict to the library server's own origins (the static pages are
        // served from here). This still allows the :8080 direct-call fallback
        // from a page loaded off this host, but blocks arbitrary websites from
        // driving a visitor's browser against the API.
        registry.addMapping("/api/**")
                .allowedOriginPatterns(
                        "http://192.168.100.150",
                        "http://192.168.100.150:*",
                        "http://localhost:*",
                        "http://127.0.0.1:*")
                .allowedMethods("GET", "POST", "OPTIONS")
                .allowedHeaders("Content-Type");
    }
}
