package com.ticketing.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Response DTO for booking information.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingResponse {

    private Long id;
    private Long userId;
    private String userName;
    private Long eventId;
    private String eventName;
    private Integer numberOfSeats;
    private BigDecimal totalAmount;
    private String status;
    private String paymentReference;
    private LocalDateTime paymentDeadline;
    private LocalDateTime createdAt;
}
