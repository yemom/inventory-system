package com.inventory.backend.chapa;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires {@link ChapaProperties} and the Chapa HTTP client. */
@Configuration
@EnableConfigurationProperties(ChapaProperties.class)
public class ChapaConfiguration {

    private static final Logger log = LoggerFactory.getLogger(ChapaConfiguration.class);

    @Bean
    public ChapaClient chapaClient(ChapaProperties properties) {
        // Safe configuration logging: presence flags only, never secret values.
        log.info("Chapa configuration: {}", properties.safeSummary());
        return new ChapaRestClient(properties);
    }
}
