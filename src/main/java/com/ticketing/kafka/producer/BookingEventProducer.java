package com.ticketing.kafka.producer;

import com.ticketing.kafka.event.BookingRequestEvent;
import com.ticketing.kafka.event.BookingResponseEvent;
import com.ticketing.kafka.event.PaymentEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

/**
 * Kafka producer service for publishing booking and payment events.
 * Handles event publishing with partition key routing.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BookingEventProducer {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${kafka.topic.booking-requests}")
    private String bookingRequestsTopic;

    @Value("${kafka.topic.booking-responses}")
    private String bookingResponsesTopic;

    @Value("${kafka.topic.payment-events}")
    private String paymentEventsTopic;

    /**
     * Publishes a booking request event to Kafka.
     * Uses eventId as partition key for ordering guarantees.
     *
     * @param event booking request event
     * @return CompletableFuture with send result
     */
    public CompletableFuture<SendResult<String, Object>> publishBookingRequest(BookingRequestEvent event) {
        log.info("Publishing booking request: {} for event: {}", event.getRequestId(), event.getEventId());
        
        return kafkaTemplate.send(bookingRequestsTopic, event.getPartitionKey(), event)
                .whenComplete((result, ex) -> {
                    if (ex == null) {
                        log.info("Booking request published successfully: {} to partition: {}",
                                event.getRequestId(), result.getRecordMetadata().partition());
                    } else {
                        log.error("Failed to publish booking request: {}", event.getRequestId(), ex);
                    }
                });
    }

    /**
     * Publishes a booking response event to Kafka.
     * Can be used for async response handling if needed.
     *
     * @param event booking response event
     */
    public void publishBookingResponse(BookingResponseEvent event) {
        log.info("Publishing booking response for request: {}, success: {}",
                event.getRequestId(), event.isSuccess());
        
        kafkaTemplate.send(bookingResponsesTopic, event.getRequestId(), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish booking response: {}", event.getRequestId(), ex);
                    }
                });
    }

    /**
     * Publishes a payment event to Kafka.
     * Uses bookingId as partition key.
     *
     * @param event payment event
     * @return CompletableFuture with send result
     */
    public CompletableFuture<SendResult<String, Object>> publishPaymentEvent(PaymentEvent event) {
        log.info("Publishing payment event for booking: {}, success: {}",
                event.getBookingId(), event.isSuccess());
        
        return kafkaTemplate.send(paymentEventsTopic, event.getPartitionKey(), event)
                .whenComplete((result, ex) -> {
                    if (ex == null) {
                        log.info("Payment event published successfully for booking: {}",
                                event.getBookingId());
                    } else {
                        log.error("Failed to publish payment event for booking: {}",
                                event.getBookingId(), ex);
                    }
                });
    }
}
