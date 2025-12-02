package com.ticketing.repository;

import com.ticketing.entity.Booking;
import com.ticketing.entity.Booking.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repository for Booking entity with optimistic locking support.
 */
@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    /**
     * Find all bookings for a user.
     */
    @Query("SELECT b FROM Booking b JOIN FETCH b.event WHERE b.user.id = :userId ORDER BY b.createdAt DESC")
    List<Booking> findByUserId(Long userId);

    /**
     * Find all bookings for an event.
     */
    @Query("SELECT b FROM Booking b WHERE b.event.id = :eventId ORDER BY b.createdAt DESC")
    List<Booking> findByEventId(Long eventId);

    /**
     * Find booking by payment reference (used for request tracking).
     */
    Optional<Booking> findByPaymentReference(String paymentReference);

    /**
     * Find expired pending bookings.
     * Used by scheduled task to cancel unpaid bookings.
     */
    @Query("SELECT b FROM Booking b WHERE b.status = :status AND b.paymentDeadline < :deadline")
    List<Booking> findExpiredBookings(BookingStatus status, LocalDateTime deadline);

    /**
     * Count bookings by status for an event.
     */
    long countByEventIdAndStatus(Long eventId, BookingStatus status);
}
