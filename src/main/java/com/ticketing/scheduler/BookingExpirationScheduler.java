package com.ticketing.scheduler;

import com.ticketing.entity.Booking;
import com.ticketing.entity.Booking.BookingStatus;
import com.ticketing.entity.Event;
import com.ticketing.repository.BookingRepository;
import com.ticketing.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Scheduled task to expire pending bookings past their payment deadline.
 * Runs every 5 minutes by default (configurable via cron expression).
 * 
 * Note: Works directly with DB for expired bookings.
 * Kafka is used for real-time booking flow, scheduler for cleanup.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BookingExpirationScheduler {

    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;

    /**
     * Finds and expires all pending bookings past their payment deadline.
     * Restores seats to the corresponding events.
     */
    @Scheduled(cron = "${booking.expiration.check.cron:0 */5 * * * *}")
    @Transactional
    public void expirePendingBookings() {
        log.info("Running booking expiration task");

        LocalDateTime now = LocalDateTime.now();
        List<Booking> expiredBookings = bookingRepository.findExpiredBookings(
            BookingStatus.PENDING, 
            now
        );

        if (expiredBookings.isEmpty()) {
            log.debug("No expired bookings found");
            return;
        }

        log.info("Found {} expired bookings", expiredBookings.size());

        int successCount = 0;
        int failureCount = 0;

        for (Booking booking : expiredBookings) {
            try {
                expireBooking(booking);
                successCount++;
            } catch (Exception e) {
                failureCount++;
                log.error("Failed to expire booking {}: {}", booking.getId(), e.getMessage(), e);
            }
        }

        log.info("Booking expiration task completed. Success: {}, Failures: {}", 
                successCount, failureCount);
    }

    /**
     * Expires a single booking and restores seats.
     */
    private void expireBooking(Booking booking) {
        log.info("Expiring booking: {}", booking.getId());

        // Restore seats
        Event event = eventRepository.findById(booking.getEvent().getId())
                .orElseThrow(() -> new RuntimeException("Event not found: " + booking.getEvent().getId()));

        for (int i = 0; i < booking.getNumberOfSeats(); i++) {
            event.incrementAvailableSeats();
        }

        booking.expire();
        
        eventRepository.save(event);
        bookingRepository.save(booking);

        log.info("Booking {} expired. Seats restored. Available seats now: {}", 
                booking.getId(), event.getAvailableSeats());
    }
}
