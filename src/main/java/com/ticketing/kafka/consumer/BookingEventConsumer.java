package com.ticketing.kafka.consumer;

import com.ticketing.entity.Booking;
import com.ticketing.entity.Booking.BookingStatus;
import com.ticketing.entity.Event;
import com.ticketing.entity.User;
import com.ticketing.exception.BusinessException;
import com.ticketing.exception.ResourceNotFoundException;
import com.ticketing.kafka.event.BookingRequestEvent;
import com.ticketing.kafka.event.BookingResponseEvent;
import com.ticketing.kafka.event.PaymentEvent;
import com.ticketing.kafka.producer.BookingEventProducer;
import com.ticketing.repository.BookingRepository;
import com.ticketing.repository.EventRepository;
import com.ticketing.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Kafka consumer for processing booking and payment events.
 * Handles booking logic with ordering guarantees through partition-based processing.
 * 
 * Concurrency Strategy:
 * - Each partition is consumed by a single consumer thread
 * - All bookings for same event go to same partition (via partition key)
 * - Sequential processing per event ensures no double booking
 * - Idempotency handled via requestId tracking
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BookingEventConsumer {

    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final BookingEventProducer eventProducer;

    @Value("${booking.payment.timeout.minutes:15}")
    private int paymentTimeoutMinutes;

    // Track processed request IDs for idempotency
    private final Map<String, Long> processedRequests = new ConcurrentHashMap<>();

    /**
     * Consumes booking request events from Kafka.
     * Processes each request sequentially within a partition.
     * 
     * @param event booking request event
     * @param partition partition number
     * @param offset message offset
     */
    @KafkaListener(
        topics = "${kafka.topic.booking-requests}",
        groupId = "${spring.kafka.consumer.group-id}",
        concurrency = "3"  // Matches number of partitions
    )
    @Transactional
    public void consumeBookingRequest(
            @Payload BookingRequestEvent event,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset) {
        
        log.info("Consuming booking request: {} from partition: {}, offset: {}",
                event.getRequestId(), partition, offset);

        // Check idempotency
        if (processedRequests.containsKey(event.getRequestId())) {
            log.info("Request {} already processed, skipping", event.getRequestId());
            return;
        }

        BookingResponseEvent response;
        
        try {
            // Process the booking
            Booking booking = processBooking(event);
            
            // Mark as processed
            processedRequests.put(event.getRequestId(), booking.getId());
            
            // Build success response
            response = BookingResponseEvent.builder()
                    .requestId(event.getRequestId())
                    .success(true)
                    .bookingId(booking.getId())
                    .eventId(booking.getEvent().getId())
                    .userId(booking.getUser().getId())
                    .numberOfSeats(booking.getNumberOfSeats())
                    .totalAmount(booking.getTotalAmount())
                    .status(booking.getStatus().name())
                    .paymentDeadline(booking.getPaymentDeadline())
                    .processedTime(LocalDateTime.now())
                    .build();
            
            log.info("Booking processed successfully: {} for request: {}",
                    booking.getId(), event.getRequestId());
            
        } catch (Exception ex) {
            log.error("Failed to process booking request: {}", event.getRequestId(), ex);
            
            // Build failure response
            response = BookingResponseEvent.builder()
                    .requestId(event.getRequestId())
                    .success(false)
                    .errorMessage(ex.getMessage())
                    .eventId(event.getEventId())
                    .userId(event.getUserId())
                    .numberOfSeats(event.getNumberOfSeats())
                    .processedTime(LocalDateTime.now())
                    .build();
        }

        // Publish response (optional, for async notification)
        eventProducer.publishBookingResponse(response);
    }

    /**
     * Processes the actual booking logic.
     * This runs sequentially for events in the same partition.
     */
    private Booking processBooking(BookingRequestEvent event) {
        // Fetch user
        User user = userRepository.findById(event.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User", event.getUserId()));

        // Fetch event (no lock needed - sequential processing per partition)
        Event eventEntity = eventRepository.findById(event.getEventId())
                .orElseThrow(() -> new ResourceNotFoundException("Event", event.getEventId()));

        // Validate event date
        if (eventEntity.getEventDate().isBefore(LocalDateTime.now())) {
            throw new BusinessException("Cannot book tickets for past events");
        }

        // Check and reserve seats
        if (eventEntity.getAvailableSeats() < event.getNumberOfSeats()) {
            log.warn("Insufficient seats for event {}. Available: {}, Requested: {}",
                    eventEntity.getId(), eventEntity.getAvailableSeats(), event.getNumberOfSeats());
            throw new BusinessException(
                String.format("Only %d seats available for this event", eventEntity.getAvailableSeats())
            );
        }

        // Decrement available seats
        for (int i = 0; i < event.getNumberOfSeats(); i++) {
            if (!eventEntity.decrementAvailableSeats()) {
                throw new BusinessException("Failed to reserve seats");
            }
        }

        // Calculate total amount
        BigDecimal totalAmount = eventEntity.getTicketPrice()
                .multiply(BigDecimal.valueOf(event.getNumberOfSeats()));

        // Create booking
        Booking booking = Booking.builder()
                .user(user)
                .event(eventEntity)
                .numberOfSeats(event.getNumberOfSeats())
                .totalAmount(totalAmount)
                .status(BookingStatus.PENDING)
                .paymentDeadline(LocalDateTime.now().plusMinutes(paymentTimeoutMinutes))
                .build();

        // Save both event and booking
        eventRepository.save(eventEntity);
        booking = bookingRepository.save(booking);

        log.info("Booking created: {}. Available seats now: {}",
                booking.getId(), eventEntity.getAvailableSeats());

        return booking;
    }

    /**
     * Consumes payment events from Kafka.
     * Processes payment confirmations/failures.
     */
    @KafkaListener(
        topics = "${kafka.topic.payment-events}",
        groupId = "${spring.kafka.consumer.group-id}",
        concurrency = "3"
    )
    @Transactional
    public void consumePaymentEvent(
            @Payload PaymentEvent event,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition) {
        
        log.info("Consuming payment event for booking: {} from partition: {}",
                event.getBookingId(), partition);

        try {
            Booking booking = bookingRepository.findById(event.getBookingId())
                    .orElseThrow(() -> new ResourceNotFoundException("Booking", event.getBookingId()));

            if (booking.getStatus() != BookingStatus.PENDING) {
                log.warn("Booking {} is not in PENDING status, current status: {}",
                        event.getBookingId(), booking.getStatus());
                return;
            }

            if (event.isSuccess()) {
                // Confirm booking
                booking.confirm(event.getPaymentReference());
                bookingRepository.save(booking);
                log.info("Booking {} confirmed via payment event", event.getBookingId());
            } else {
                // Cancel booking and restore seats
                Event eventEntity = eventRepository.findById(booking.getEvent().getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Event", booking.getEvent().getId()));

                for (int i = 0; i < booking.getNumberOfSeats(); i++) {
                    eventEntity.incrementAvailableSeats();
                }

                booking.cancel(event.getPaymentReference());
                
                eventRepository.save(eventEntity);
                bookingRepository.save(booking);
                
                log.info("Booking {} cancelled via payment event. Seats restored.", event.getBookingId());
            }

        } catch (Exception ex) {
            log.error("Failed to process payment event for booking: {}",
                    event.getBookingId(), ex);
            // In production, consider DLQ (Dead Letter Queue) for failed events
        }
    }

    /**
     * Cleans up old processed request IDs to prevent memory leak.
     * Should be called periodically or implement LRU cache.
     */
    public void cleanupProcessedRequests(int maxSize) {
        if (processedRequests.size() > maxSize) {
            log.info("Cleaning up processed requests cache");
            // Simple cleanup - in production use LRU or time-based expiry
            processedRequests.clear();
        }
    }
}
