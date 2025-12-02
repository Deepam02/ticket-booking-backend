package com.ticketing.service;

import com.ticketing.dto.BookingResponse;
import com.ticketing.dto.PaymentRequest;
import com.ticketing.exception.BusinessException;
import com.ticketing.kafka.event.PaymentEvent;
import com.ticketing.kafka.producer.BookingEventProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * Payment service with Kafka-based event-driven architecture.
 * Publishes payment events to Kafka for asynchronous processing.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final BookingServiceAsync bookingService;
    private final BookingEventProducer eventProducer;

    /**
     * Processes payment for a booking by publishing to Kafka.
     * Consumer will handle actual booking state changes.
     * 
     * @param request payment request
     * @return current booking state
     */
    public BookingResponse processPayment(PaymentRequest request) {
        log.info("Processing payment for booking: {}", request.getBookingId());

        // Validate payment reference
        if (request.getPaymentReference() == null || request.getPaymentReference().trim().isEmpty()) {
            throw new BusinessException("Payment reference is required");
        }

        // Create payment event
        PaymentEvent event = PaymentEvent.builder()
                .bookingId(request.getBookingId())
                .success(request.getSuccess())
                .paymentReference(request.getPaymentReference())
                .eventTime(LocalDateTime.now())
                .build();

        // Publish to Kafka
        eventProducer.publishPaymentEvent(event);

        log.info("Payment event published for booking: {}, success: {}",
                request.getBookingId(), request.getSuccess());

        // Return current booking state
        return bookingService.getBookingById(request.getBookingId());
    }

    /**
     * Simulates payment confirmation.
     * Can be called to test successful payment flow.
     */
    public BookingResponse confirmPayment(Long bookingId, String paymentReference) {
        log.info("Confirming payment for booking: {}", bookingId);
        
        PaymentEvent event = PaymentEvent.builder()
                .bookingId(bookingId)
                .success(true)
                .paymentReference(paymentReference)
                .eventTime(LocalDateTime.now())
                .build();

        eventProducer.publishPaymentEvent(event);
        
        return bookingService.getBookingById(bookingId);
    }

    /**
     * Simulates payment failure.
     * Can be called to test failed payment flow.
     */
    public BookingResponse failPayment(Long bookingId, String reason) {
        log.info("Failing payment for booking: {}", bookingId);
        
        PaymentEvent event = PaymentEvent.builder()
                .bookingId(bookingId)
                .success(false)
                .paymentReference("Payment failed: " + reason)
                .eventTime(LocalDateTime.now())
                .build();

        eventProducer.publishPaymentEvent(event);
        
        return bookingService.getBookingById(bookingId);
    }
}
