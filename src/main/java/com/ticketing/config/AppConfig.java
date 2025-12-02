package com.ticketing.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Application configuration.
 * Enables scheduling for booking expiration.
 */
@Configuration
@EnableScheduling
public class AppConfig {
}
