package com.ticketing.repository;

import com.ticketing.entity.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository for Event entity with optimistic locking support.
 */
@Repository
public interface EventRepository extends JpaRepository<Event, Long> {

    /**
     * Find upcoming events.
     */
    List<Event> findByEventDateAfterOrderByEventDateAsc(LocalDateTime date);

    /**
     * Find events with available seats.
     */
    @Query("SELECT e FROM Event e WHERE e.availableSeats > 0 AND e.eventDate > :date ORDER BY e.eventDate ASC")
    List<Event> findAvailableEvents(LocalDateTime date);
}
