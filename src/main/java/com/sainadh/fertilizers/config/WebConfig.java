package com.sainadh.fertilizers.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/**
 * WebConfig — provides a configured RestTemplate bean for calling
 * the Python AI microservice (port 5000).
 *
 * Connect timeout : 10 s  (fast-fail if service is not running)
 * Read timeout    : 60 s  (ViT + RAG inference can take up to ~30 s on CPU)
 */
@Configuration
public class WebConfig {

    @Value("${python.ai.service.timeout-seconds:60}")
    private int readTimeoutSeconds;

    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder) {
        return builder
                .setConnectTimeout(Duration.ofSeconds(10))
                .setReadTimeout(Duration.ofSeconds(readTimeoutSeconds))
                .build();
    }
}
