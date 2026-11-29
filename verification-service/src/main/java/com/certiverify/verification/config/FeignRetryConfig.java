package com.certiverify.verification.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import feign.Retryer;

/**
 * Verification only performs idempotent GET calls, so it is safe to retry.
 * Every retry goes back through the Eureka load balancer, which hands the
 * request to the NEXT Certificate Service instance - so one crashed instance
 * does not fail a verification while another instance is healthy.
 *
 * 3 attempts, 200 ms back-off growing to at most 1 s.
 */
@Configuration
public class FeignRetryConfig {

    @Bean
    public Retryer feignRetryer() {
        return new Retryer.Default(200, 1000, 3);
    }
}
