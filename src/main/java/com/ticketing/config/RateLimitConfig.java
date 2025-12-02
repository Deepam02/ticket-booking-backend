package com.ticketing.config;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rate limiting configuration using Bucket4j.
 * Implements token bucket algorithm for API rate limiting.
 */
@Configuration
public class RateLimitConfig {

    private final Map<String, Bucket> cache = new ConcurrentHashMap<>();

    /**
     * Creates a bucket for rate limiting per IP address.
     * Default: 100 requests per minute per IP.
     */
    public Bucket resolveBucket(String key) {
        return cache.computeIfAbsent(key, k -> createNewBucket());
    }

    /**
     * Creates a new bucket with configured limits.
     * Capacity: 100 tokens
     * Refill: 100 tokens per minute (greedy refill)
     */
    private Bucket createNewBucket() {
        Bandwidth limit = Bandwidth.builder()
                .capacity(100)
                .refillGreedy(100, Duration.ofMinutes(1))
                .build();
        return Bucket.builder()
                .addLimit(limit)
                .build();
    }

    /**
     * Creates a stricter bucket for booking endpoints.
     * Capacity: 10 requests per minute
     */
    public Bucket resolveBookingBucket(String key) {
        return cache.computeIfAbsent("booking:" + key, k -> createBookingBucket());
    }

    private Bucket createBookingBucket() {
        Bandwidth limit = Bandwidth.builder()
                .capacity(10)
                .refillGreedy(10, Duration.ofMinutes(1))
                .build();
        return Bucket.builder()
                .addLimit(limit)
                .build();
    }
}
