package com.ticketing.kafka.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Event representing the result of a booking request.
 * Published to Kafka after processing booking request.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingResponseEvent {

    private String requestId;            // Original request ID
    private boolean success;             // Whether booking succeeded
    private Long bookingId;              // Created booking ID (if successful)
    private String errorMessage;         // Error message (if failed)
    private Long eventId;
    private Long userId;
    private Integer numberOfSeats;
    private BigDecimal totalAmount;
    private String status;
    private LocalDateTime paymentDeadline;
    private LocalDateTime processedTime;
}
