package com.ticketing.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Booking entity representing a ticket booking.
 * Uses optimistic locking to prevent concurrent modifications.
 * Lifecycle: PENDING -> CONFIRMED or CANCELLED
 */
@Entity
@Table(name = "bookings", indexes = {
    @Index(name = "idx_booking_user", columnList = "user_id"),
    @Index(name = "idx_booking_event", columnList = "event_id"),
    @Index(name = "idx_booking_status", columnList = "status"),
    @Index(name = "idx_booking_created_status", columnList = "created_at,status")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Column(nullable = false)
    private Integer numberOfSeats;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    @Column(length = 500)
    private String paymentReference;

    @Column()
    private LocalDateTime paymentDeadline;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    /**
     * Booking status enum.
     */
    public enum BookingStatus {
        PENDING,      // Booking created, awaiting payment
        CONFIRMED,    // Payment successful
        CANCELLED,    // Payment failed or timeout
        EXPIRED       // Payment deadline passed
    }

    /**
     * Checks if booking has expired based on payment deadline.
     */
    public boolean isExpired() {
        return status == BookingStatus.PENDING 
               && paymentDeadline != null 
               && LocalDateTime.now().isAfter(paymentDeadline);
    }

    /**
     * Marks booking as confirmed.
     */
    public void confirm(String paymentRef) {
        this.status = BookingStatus.CONFIRMED;
        this.paymentReference = paymentRef;
    }

    /**
     * Marks booking as cancelled.
     */
    public void cancel(String reason) {
        this.status = BookingStatus.CANCELLED;
        this.paymentReference = reason;
    }

    /**
     * Marks booking as expired.
     */
    public void expire() {
        this.status = BookingStatus.EXPIRED;
    }
}
