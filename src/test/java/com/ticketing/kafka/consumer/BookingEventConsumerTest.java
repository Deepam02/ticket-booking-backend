package com.ticketing.kafka.consumer;

import com.ticketing.entity.Booking;
import com.ticketing.entity.Event;
import com.ticketing.entity.User;
import com.ticketing.kafka.event.BookingRequestEvent;
import com.ticketing.kafka.event.PaymentEvent;
import com.ticketing.kafka.producer.BookingEventProducer;
import com.ticketing.repository.BookingRepository;
import com.ticketing.repository.EventRepository;
import com.ticketing.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for BookingEventConsumer with embedded Kafka.
 * Tests individual consumer methods and idempotency mechanisms.
 */
@SpringBootTest
@EmbeddedKafka(
    partitions = 3,
    topics = {"booking-requests-test", "booking-responses-test", "payment-events-test"}
)
@DirtiesContext
class BookingEventConsumerTest {

    @Autowired
    private BookingEventProducer eventProducer;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private UserRepository userRepository;

    private Event testEvent;
    private User testUser;

    @BeforeEach
    void setUp() {
        // Clear repositories
        bookingRepository.deleteAll();

        // Create test event
        testEvent = Event.builder()
                .name("Test Concert")
                .description("Test Description")
                .eventDate(LocalDateTime.now().plusDays(30))
                .venue("Test Venue")
                .totalSeats(100)
                .availableSeats(100)
                .ticketPrice(BigDecimal.valueOf(50.00))
                .build();
        testEvent = eventRepository.save(testEvent);

        // Create test user
        testUser = User.builder()
                .name("Test User")
                .email("test@example.com")
                .phone("1234567890")
                .build();
        testUser = userRepository.save(testUser);
    }

    @Test
    void testHandleBookingRequest_Success() {
        String requestId = UUID.randomUUID().toString();
        BookingRequestEvent event = BookingRequestEvent.builder()
                .requestId(requestId)
                .eventId(testEvent.getId())
                .userId(testUser.getId())
                .numberOfSeats(5)
                .requestTime(LocalDateTime.now())
                .build();

        eventProducer.publishBookingRequest(event);

        // Wait for consumer to process
        await().atMost(10, TimeUnit.SECONDS)
                .until(() -> bookingRepository.count() > 0);

        // Verify booking was created
        Booking booking = bookingRepository.findAll().get(0);
        assertNotNull(booking);
        assertEquals(testEvent.getId(), booking.getEvent().getId());
        assertEquals(testUser.getId(), booking.getUser().getId());
        assertEquals(5, booking.getNumberOfSeats());
        assertEquals(Booking.BookingStatus.PENDING, booking.getStatus());
        assertEquals(BigDecimal.valueOf(250.00), booking.getTotalAmount());

        // Verify seats were decremented
        Event updatedEvent = eventRepository.findById(testEvent.getId()).orElseThrow();
        assertEquals(95, updatedEvent.getAvailableSeats());
    }

    @Test
    void testHandleBookingRequest_InsufficientSeats() {
        String requestId = UUID.randomUUID().toString();
        BookingRequestEvent event = BookingRequestEvent.builder()
                .requestId(requestId)
                .eventId(testEvent.getId())
                .userId(testUser.getId())
                .numberOfSeats(150) // More than available
                .requestTime(LocalDateTime.now())
                .build();

        eventProducer.publishBookingRequest(event);

        // Wait a bit and ensure no booking was created
        await().pollDelay(2, TimeUnit.SECONDS)
                .atMost(5, TimeUnit.SECONDS)
                .until(() -> true);

        assertEquals(0, bookingRepository.count(), "No booking should be created for insufficient seats");

        // Verify seats were not changed
        Event updatedEvent = eventRepository.findById(testEvent.getId()).orElseThrow();
        assertEquals(100, updatedEvent.getAvailableSeats());
    }

    @Test
    void testHandleBookingRequest_Idempotency() {
        String requestId = UUID.randomUUID().toString();
        BookingRequestEvent event = BookingRequestEvent.builder()
                .requestId(requestId)
                .eventId(testEvent.getId())
                .userId(testUser.getId())
                .numberOfSeats(3)
                .requestTime(LocalDateTime.now())
                .build();

        // Publish the same event twice
        eventProducer.publishBookingRequest(event);
        eventProducer.publishBookingRequest(event);

        // Wait for processing
        await().atMost(10, TimeUnit.SECONDS)
                .until(() -> bookingRepository.count() > 0);

        // Ensure only one booking was created
        assertEquals(1, bookingRepository.count(), "Only one booking should be created due to idempotency");

        Event updatedEvent = eventRepository.findById(testEvent.getId()).orElseThrow();
        assertEquals(97, updatedEvent.getAvailableSeats(), "Seats should only be decremented once");
    }

    @Test
    void testHandlePaymentEvent_Confirmation() {
        // First create a booking
        Booking booking = Booking.builder()
                .event(testEvent)
                .user(testUser)
                .numberOfSeats(2)
                .totalAmount(BigDecimal.valueOf(100.00))
                .createdAt(LocalDateTime.now())
                .status(Booking.BookingStatus.PENDING)
                .build();
        booking = bookingRepository.save(booking);

        // Publish payment success event
        PaymentEvent paymentEvent = PaymentEvent.builder()
                .bookingId(booking.getId())
                .success(true)
                .paymentReference("PAY-12345")
                .eventTime(LocalDateTime.now())
                .build();

        eventProducer.publishPaymentEvent(paymentEvent);

        // Wait for processing
        Long bookingId = booking.getId();
        await().atMost(10, TimeUnit.SECONDS)
                .until(() -> {
                    Booking b = bookingRepository.findById(bookingId).orElse(null);
                    return b != null && b.getStatus() == Booking.BookingStatus.CONFIRMED;
                });

        Booking confirmedBooking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals(Booking.BookingStatus.CONFIRMED, confirmedBooking.getStatus());
        assertEquals("PAY-12345", confirmedBooking.getPaymentReference());
    }

    @Test
    void testHandlePaymentEvent_Cancellation() {
        // Create a booking
        Booking booking = Booking.builder()
                .event(testEvent)
                .user(testUser)
                .numberOfSeats(4)
                .totalAmount(BigDecimal.valueOf(200.00))
                .createdAt(LocalDateTime.now())
                .status(Booking.BookingStatus.PENDING)
                .build();
        booking = bookingRepository.save(booking);

        // Decrement seats to simulate reservation
        for (int i = 0; i < 4; i++) {
            testEvent.decrementAvailableSeats();
        }
        eventRepository.save(testEvent);

        int initialAvailableSeats = testEvent.getAvailableSeats();

        // Publish payment failure event
        PaymentEvent paymentEvent = PaymentEvent.builder()
                .bookingId(booking.getId())
                .success(false)
                .paymentReference("Payment failed")
                .eventTime(LocalDateTime.now())
                .build();

        eventProducer.publishPaymentEvent(paymentEvent);

        // Wait for processing
        Long bookingId = booking.getId();
        await().atMost(10, TimeUnit.SECONDS)
                .until(() -> {
                    Booking b = bookingRepository.findById(bookingId).orElse(null);
                    return b != null && b.getStatus() == Booking.BookingStatus.CANCELLED;
                });

        Booking cancelledBooking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals(Booking.BookingStatus.CANCELLED, cancelledBooking.getStatus());

        // Verify seats were restored
        Event updatedEvent = eventRepository.findById(testEvent.getId()).orElseThrow();
        assertEquals(initialAvailableSeats + 4, updatedEvent.getAvailableSeats());
    }

    @Test
    void testPartitionOrderingForSameEvent() {
        // Create multiple bookings for the same event
        // They should all go to the same partition and be processed sequentially
        for (int i = 0; i < 5; i++) {
            String requestId = UUID.randomUUID().toString();
            BookingRequestEvent event = BookingRequestEvent.builder()
                    .requestId(requestId)
                    .eventId(testEvent.getId())
                    .userId(testUser.getId())
                    .numberOfSeats(2)
                    .requestTime(LocalDateTime.now())
                    .build();
            eventProducer.publishBookingRequest(event);
        }

        // Wait for all to be processed
        await().atMost(15, TimeUnit.SECONDS)
                .until(() -> bookingRepository.count() == 5);

        // Verify all bookings were created successfully
        assertEquals(5, bookingRepository.count());

        // Verify seats were correctly decremented
        Event updatedEvent = eventRepository.findById(testEvent.getId()).orElseThrow();
        assertEquals(90, updatedEvent.getAvailableSeats(), "10 seats should be booked (5 bookings x 2 seats)");
    }
}
