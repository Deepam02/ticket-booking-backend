package com.ticketing.kafka.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Event representing payment processing.
 * Published when payment is confirmed or failed.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentEvent {

    private Long bookingId;
    private boolean success;
    private String paymentReference;
    private LocalDateTime eventTime;

    public String getPartitionKey() {
        return String.valueOf(bookingId);
    }
}
