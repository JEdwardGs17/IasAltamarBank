package com.iasaltamar.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.config.CorsRegistry;
import org.springframework.web.reactive.config.WebFluxConfigurer;

@Configuration
public class CorsConfig implements WebFluxConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/v1/**")
                .allowedOrigins("http://localhost:4201")
                .allowedMethods("GET", "POST")
                .allowedHeaders("Content-Type", "X-Cliente-Id", "Idempotency-Key");
    }
}
