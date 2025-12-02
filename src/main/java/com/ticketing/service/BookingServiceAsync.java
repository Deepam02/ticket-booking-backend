package com.ticketing.service;

import com.ticketing.dto.BookingResponse;
import com.ticketing.dto.CreateBookingRequest;
import com.ticketing.entity.Booking;
import com.ticketing.entity.Booking.BookingStatus;
import com.ticketing.exception.ResourceNotFoundException;
import com.ticketing.kafka.event.BookingRequestEvent;
import com.ticketing.kafka.producer.BookingEventProducer;
import com.ticketing.repository.BookingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service for managing bookings with Kafka-based event-driven architecture.
 * 
 * Booking Flow:
 * 1. API receives booking request
 * 2. Service publishes event to Kafka
 * 3. Returns pending response to client
 * 4. Consumer processes event asynchronously
 * 5. Booking is created/failed based on seat availability
 * 
 * Concurrency Strategy:
 * - Kafka partition ordering ensures sequential processing per event
 * - All bookings for same event go to same partition
 * - No locks needed - ordering handled by Kafka
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BookingServiceAsync {

    private final BookingRepository bookingRepository;
    private final BookingEventProducer eventProducer;

    /**
     * Creates a booking request by publishing to Kafka.
     * Returns immediately with request ID for tracking.
     * 
     * @param request booking creation request
     * @return pending response with request ID
     */
    public BookingResponse createBookingAsync(CreateBookingRequest request) {
        log.info("Creating async booking for user {} and event {}", request.getUserId(), request.getEventId());

        // Generate unique request ID for idempotency and tracking
        String requestId = UUID.randomUUID().toString();

        // Create booking request event
        BookingRequestEvent event = BookingRequestEvent.builder()
                .requestId(requestId)
                .eventId(request.getEventId())
                .userId(request.getUserId())
                .numberOfSeats(request.getNumberOfSeats())
                .requestTime(LocalDateTime.now())
                .build();

        // Publish to Kafka (non-blocking)
        eventProducer.publishBookingRequest(event);

        log.info("Booking request published: {} for event: {}", requestId, request.getEventId());

        // Return pending response
        return BookingResponse.builder()
                .eventId(request.getEventId())
                .userId(request.getUserId())
                .numberOfSeats(request.getNumberOfSeats())
                .status("PROCESSING")
                .paymentReference(requestId)  // Use requestId for tracking
                .createdAt(LocalDateTime.now())
                .build();
    }

    @Transactional(readOnly = true)
    public BookingResponse getBookingById(Long id) {
        log.debug("Fetching booking with id: {}", id);
        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", id));
        return mapToResponse(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getBookingsByUserId(Long userId) {
        log.debug("Fetching bookings for user: {}", userId);
        return bookingRepository.findByUserId(userId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getBookingsByEventId(Long eventId) {
        log.debug("Fetching bookings for event: {}", eventId);
        return bookingRepository.findByEventId(eventId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    /**
     * Finds booking by request ID (tracking ID).
     * Useful for checking status of async booking.
     */
    @Transactional(readOnly = true)
    public BookingResponse getBookingByRequestId(String requestId) {
        log.debug("Fetching booking with requestId: {}", requestId);
        Booking booking = bookingRepository.findByPaymentReference(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with requestId: " + requestId));
        return mapToResponse(booking);
    }

    /**
     * Cancels a booking directly (synchronous operation).
     * Used for user-initiated cancellations.
     */
    @Transactional
    public BookingResponse cancelBooking(Long bookingId, String reason) {
        log.info("Cancelling booking: {}", bookingId);

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", bookingId));

        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            throw new com.ticketing.exception.BusinessException("Confirmed bookings cannot be cancelled");
        }

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new com.ticketing.exception.BusinessException("Only pending bookings can be cancelled");
        }

        // Note: Seat restoration should be handled by Kafka consumer for consistency
        // For now, we'll publish a payment failure event
        com.ticketing.kafka.event.PaymentEvent paymentEvent = com.ticketing.kafka.event.PaymentEvent.builder()
                .bookingId(bookingId)
                .success(false)
                .paymentReference(reason)
                .eventTime(LocalDateTime.now())
                .build();

        eventProducer.publishPaymentEvent(paymentEvent);

        log.info("Published cancellation event for booking: {}", bookingId);

        // Return current state (will be updated by consumer)
        return mapToResponse(booking);
    }

    private BookingResponse mapToResponse(Booking booking) {
        return BookingResponse.builder()
                .id(booking.getId())
                .userId(booking.getUser().getId())
                .userName(booking.getUser().getName())
                .eventId(booking.getEvent().getId())
                .eventName(booking.getEvent().getName())
                .numberOfSeats(booking.getNumberOfSeats())
                .totalAmount(booking.getTotalAmount())
                .status(booking.getStatus().name())
                .paymentReference(booking.getPaymentReference())
                .paymentDeadline(booking.getPaymentDeadline())
                .createdAt(booking.getCreatedAt())
                .build();
    }
}
