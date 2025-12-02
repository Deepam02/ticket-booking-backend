package com.ticketing.integration;

import com.ticketing.dto.CreateBookingRequest;
import com.ticketing.dto.CreateEventRequest;
import com.ticketing.dto.CreateUserRequest;
import com.ticketing.dto.EventResponse;
import com.ticketing.dto.UserResponse;
import com.ticketing.entity.Booking;
import com.ticketing.entity.Booking.BookingStatus;
import com.ticketing.kafka.event.BookingRequestEvent;
import com.ticketing.kafka.event.PaymentEvent;
import com.ticketing.kafka.producer.BookingEventProducer;
import com.ticketing.repository.BookingRepository;
import com.ticketing.repository.EventRepository;
import com.ticketing.service.EventService;
import com.ticketing.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for Kafka-based concurrent booking scenarios.
 * Tests the system's ability to handle multiple simultaneous booking requests
 * using Kafka partitioning for ordering guarantees.
 */
@SpringBootTest
@EmbeddedKafka(
    partitions = 3,
    topics = {"booking-requests-test", "booking-responses-test", "payment-events-test"}
)
@DirtiesContext
class KafkaConcurrentBookingIntegrationTest {

    @Autowired
    private BookingEventProducer eventProducer;

    @Autowired
    private EventService eventService;

    @Autowired
    private UserService userService;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private EventRepository eventRepository;

    private EventResponse testEvent;
    private List<UserResponse> testUsers;

    @BeforeEach
    void setUp() {
        // Create test event with limited seats
        CreateEventRequest eventRequest = CreateEventRequest.builder()
                .name("Limited Kafka Concert")
                .description("Concert with limited seats for Kafka testing")
                .eventDate(LocalDateTime.now().plusDays(30))
                .venue("Test Arena")
                .totalSeats(10)
                .ticketPrice(BigDecimal.valueOf(50.00))
                .build();
        testEvent = eventService.createEvent(eventRequest);

        // Create test users
        testUsers = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            CreateUserRequest userRequest = CreateUserRequest.builder()
                    .name("User " + i)
                    .email("kafkauser" + i + "@test.com")
                    .phone("123456789" + i)
                    .build();
            testUsers.add(userService.createUser(userRequest));
        }
    }

    /**
     * Tests concurrent booking via Kafka where multiple users try to book the last available seats.
     * Kafka partition ordering ensures no double booking.
     */
    @Test
    void testKafkaConcurrentBooking_PreventDoubleBooking() throws InterruptedException {
        int numberOfThreads = 20;
        int seatsPerBooking = 1;
        ExecutorService executorService = Executors.newFixedThreadPool(numberOfThreads);
        CountDownLatch latch = new CountDownLatch(1);
        
        List<Future<String>> futures = new ArrayList<>();

        // Publish booking requests concurrently to Kafka
        for (int i = 0; i < numberOfThreads; i++) {
            final int userIndex = i;
            Future<String> future = executorService.submit(() -> {
                try {
                    latch.await(); // Wait for all threads to be ready
                    
                    String requestId = UUID.randomUUID().toString();
                    BookingRequestEvent event = BookingRequestEvent.builder()
                            .requestId(requestId)
                            .eventId(testEvent.getId())
                            .userId(testUsers.get(userIndex).getId())
                            .numberOfSeats(seatsPerBooking)
                            .requestTime(LocalDateTime.now())
                            .build();
                    
                    eventProducer.publishBookingRequest(event);
                    return requestId;
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            futures.add(future);
        }

        // Start all threads simultaneously
        latch.countDown();
        executorService.shutdown();
        executorService.awaitTermination(10, TimeUnit.SECONDS);

        // Wait for Kafka consumers to process all events
        await().atMost(15, TimeUnit.SECONDS)
                .until(() -> bookingRepository.count() >= 10);

        // Verify results
        List<Booking> allBookings = bookingRepository.findAll();
        long successfulBookings = allBookings.stream()
                .filter(b -> b.getStatus() == BookingStatus.PENDING)
                .count();

        System.out.println("Total bookings created: " + allBookings.size());
        System.out.println("Successful bookings: " + successfulBookings);

        assertEquals(10, successfulBookings, "Only 10 bookings should succeed (matching available seats)");

        // Verify final event state
        EventResponse finalEvent = eventService.getEventById(testEvent.getId());
        assertEquals(0, finalEvent.getAvailableSeats(), "All seats should be booked");
    }

    /**
     * Tests Kafka-based payment processing.
     */
    @Test
    void testKafkaPaymentProcessing() throws InterruptedException {
        // Create a booking via Kafka
        String requestId = UUID.randomUUID().toString();
        BookingRequestEvent bookingEvent = BookingRequestEvent.builder()
                .requestId(requestId)
                .eventId(testEvent.getId())
                .userId(testUsers.get(0).getId())
                .numberOfSeats(2)
                .requestTime(LocalDateTime.now())
                .build();

        eventProducer.publishBookingRequest(bookingEvent);

        // Wait for booking to be created
        await().atMost(10, TimeUnit.SECONDS)
                .until(() -> bookingRepository.count() > 0);

        Booking booking = bookingRepository.findAll().get(0);
        assertEquals(BookingStatus.PENDING, booking.getStatus());

        // Publish payment success event
        PaymentEvent paymentEvent = PaymentEvent.builder()
                .bookingId(booking.getId())
                .success(true)
                .paymentReference("PAY-KAFKA-123")
                .eventTime(LocalDateTime.now())
                .build();

        eventProducer.publishPaymentEvent(paymentEvent);

        // Wait for payment to be processed
        await().atMost(10, TimeUnit.SECONDS)
                .until(() -> {
                    Booking updatedBooking = bookingRepository.findById(booking.getId()).orElse(null);
                    return updatedBooking != null && updatedBooking.getStatus() == BookingStatus.CONFIRMED;
                });

        Booking confirmedBooking = bookingRepository.findById(booking.getId()).orElseThrow();
        assertEquals(BookingStatus.CONFIRMED, confirmedBooking.getStatus());
        assertEquals("PAY-KAFKA-123", confirmedBooking.getPaymentReference());
    }

    /**
     * Tests that cancellation via Kafka restores seats correctly.
     */
    @Test
    void testKafkaBookingCancellation_RestoresSeats() throws InterruptedException {
        // Create a booking
        String requestId = UUID.randomUUID().toString();
        BookingRequestEvent bookingEvent = BookingRequestEvent.builder()
                .requestId(requestId)
                .eventId(testEvent.getId())
                .userId(testUsers.get(0).getId())
                .numberOfSeats(3)
                .requestTime(LocalDateTime.now())
                .build();

        eventProducer.publishBookingRequest(bookingEvent);

        // Wait for booking to be created
        await().atMost(10, TimeUnit.SECONDS)
                .until(() -> bookingRepository.count() > 0);

        Booking booking = bookingRepository.findAll().get(0);
        
        // Verify seats were decremented
        EventResponse eventAfterBooking = eventService.getEventById(testEvent.getId());
        assertEquals(7, eventAfterBooking.getAvailableSeats());

        // Publish payment failure event (cancellation)
        PaymentEvent paymentEvent = PaymentEvent.builder()
                .bookingId(booking.getId())
                .success(false)
                .paymentReference("Payment declined")
                .eventTime(LocalDateTime.now())
                .build();

        eventProducer.publishPaymentEvent(paymentEvent);

        // Wait for cancellation to be processed
        await().atMost(10, TimeUnit.SECONDS)
                .until(() -> {
                    Booking updatedBooking = bookingRepository.findById(booking.getId()).orElse(null);
                    return updatedBooking != null && updatedBooking.getStatus() == BookingStatus.CANCELLED;
                });

        // Verify seats were restored
        EventResponse finalEvent = eventService.getEventById(testEvent.getId());
        assertEquals(10, finalEvent.getAvailableSeats(), "Seats should be restored after cancellation");
    }
}
