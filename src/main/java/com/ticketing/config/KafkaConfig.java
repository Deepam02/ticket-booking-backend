package com.ticketing.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Kafka configuration for event-driven booking system.
 * Creates topics with partitioning strategy for ordering guarantees.
 */
@Configuration
@EnableKafka
public class KafkaConfig {

    @Value("${kafka.topic.booking-requests}")
    private String bookingRequestsTopic;

    @Value("${kafka.topic.booking-responses}")
    private String bookingResponsesTopic;

    @Value("${kafka.topic.payment-events}")
    private String paymentEventsTopic;

    /**
     * Booking requests topic with 3 partitions.
     * Partitioning strategy: event ID % partitions
     * Ensures all bookings for same event go to same partition for ordering.
     */
    @Bean
    public NewTopic bookingRequestsTopic() {
        return TopicBuilder.name(bookingRequestsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    /**
     * Booking responses topic for async responses.
     */
    @Bean
    public NewTopic bookingResponsesTopic() {
        return TopicBuilder.name(bookingResponsesTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    /**
     * Payment events topic.
     */
    @Bean
    public NewTopic paymentEventsTopic() {
        return TopicBuilder.name(paymentEventsTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
