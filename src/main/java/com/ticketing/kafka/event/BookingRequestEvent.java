package com.ticketing.kafka.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Event representing a booking request.
 * Published to Kafka when user initiates a booking.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingRequestEvent {

    private String requestId;           // Unique request ID for idempotency
    private Long eventId;                // Event to book
    private Long userId;                 // User making the booking
    private Integer numberOfSeats;       // Number of seats to book
    private LocalDateTime requestTime;   // When the request was made

    /**
     * Returns partition key for Kafka.
     * Uses eventId to ensure all bookings for same event go to same partition.
     */
    public String getPartitionKey() {
        return String.valueOf(eventId);
    }
}
