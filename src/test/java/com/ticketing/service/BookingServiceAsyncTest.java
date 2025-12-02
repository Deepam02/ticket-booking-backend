package com.ticketing.service;

import com.ticketing.dto.CreateBookingRequest;
import com.ticketing.entity.Booking;
import com.ticketing.entity.Event;
import com.ticketing.entity.User;
import com.ticketing.kafka.producer.BookingEventProducer;
import com.ticketing.repository.BookingRepository;
import com.ticketing.repository.EventRepository;
import com.ticketing.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for BookingServiceAsync.
 */
@ExtendWith(MockitoExtension.class)
class BookingServiceAsyncTest {

    @Mock
    private BookingEventProducer eventProducer;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private BookingServiceAsync bookingServiceAsync;

    private Event testEvent;
    private User testUser;

    @BeforeEach
    void setUp() {
        testEvent = Event.builder()
                .id(1L)
                .name("Test Concert")
                .description("Test Description")
                .eventDate(LocalDateTime.now().plusDays(30))
                .venue("Test Venue")
                .totalSeats(100)
                .availableSeats(50)
                .ticketPrice(BigDecimal.valueOf(100.00))
                .build();

        testUser = User.builder()
                .id(1L)
                .name("Test User")
                .email("test@example.com")
                .phone("1234567890")
                .build();
    }

    @Test
    void testCreateBookingAsync_Success() {
        CreateBookingRequest request = CreateBookingRequest.builder()
                .eventId(1L)
                .userId(1L)
                .numberOfSeats(5)
                .build();

        when(eventRepository.findById(1L)).thenReturn(Optional.of(testEvent));
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));

        com.ticketing.dto.BookingResponse response = bookingServiceAsync.createBookingAsync(request);

        // Verify response
        assertNotNull(response);
        assertEquals("PROCESSING", response.getStatus());
        assertNotNull(response.getPaymentReference()); // This is the requestId
        String requestId = response.getPaymentReference();

        // Verify event was published to Kafka
        ArgumentCaptor<com.ticketing.kafka.event.BookingRequestEvent> eventCaptor = 
                ArgumentCaptor.forClass(com.ticketing.kafka.event.BookingRequestEvent.class);
        verify(eventProducer).publishBookingRequest(eventCaptor.capture());

        com.ticketing.kafka.event.BookingRequestEvent capturedEvent = eventCaptor.getValue();
        assertEquals(requestId, capturedEvent.getRequestId());
        assertEquals(1L, capturedEvent.getEventId());
        assertEquals(1L, capturedEvent.getUserId());
        assertEquals(5, capturedEvent.getNumberOfSeats());
        assertNotNull(capturedEvent.getRequestTime());
    }

    @Test
    void testCreateBookingAsync_EventNotFound() {
        CreateBookingRequest request = CreateBookingRequest.builder()
                .eventId(999L)
                .userId(1L)
                .numberOfSeats(5)
                .build();

        when(eventRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> bookingServiceAsync.createBookingAsync(request));
        verify(eventProducer, never()).publishBookingRequest(any());
    }

    @Test
    void testCreateBookingAsync_UserNotFound() {
        CreateBookingRequest request = CreateBookingRequest.builder()
                .eventId(1L)
                .userId(999L)
                .numberOfSeats(5)
                .build();

        when(eventRepository.findById(1L)).thenReturn(Optional.of(testEvent));
        when(userRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> bookingServiceAsync.createBookingAsync(request));
        verify(eventProducer, never()).publishBookingRequest(any());
    }

    @Test
    void testGetBookingByRequestId_Found() {
        Booking booking = Booking.builder()
                .id(1L)
                .event(testEvent)
                .user(testUser)
                .numberOfSeats(3)
                .totalAmount(BigDecimal.valueOf(300.00))
                .createdAt(LocalDateTime.now())
                .status(Booking.BookingStatus.CONFIRMED)
                .paymentReference("REQ-123")
                .build();

        when(bookingRepository.findByPaymentReference("REQ-123")).thenReturn(Optional.of(booking));

        com.ticketing.dto.BookingResponse result = bookingServiceAsync.getBookingByRequestId("REQ-123");

        assertNotNull(result);
        assertEquals(booking.getId(), result.getId());
        assertEquals("REQ-123", result.getPaymentReference());
    }

    @Test
    void testGetBookingByRequestId_NotFound() {
        when(bookingRepository.findByPaymentReference("REQ-999")).thenReturn(Optional.empty());

        assertThrows(com.ticketing.exception.ResourceNotFoundException.class,
                () -> bookingServiceAsync.getBookingByRequestId("REQ-999"));
    }

    @Test
    void testCreateBookingAsync_GeneratesUniqueRequestIds() {
        CreateBookingRequest request = CreateBookingRequest.builder()
                .eventId(1L)
                .userId(1L)
                .numberOfSeats(2)
                .build();

        when(eventRepository.findById(1L)).thenReturn(Optional.of(testEvent));
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));

        // Create multiple bookings and ensure unique request IDs
        com.ticketing.dto.BookingResponse response1 = bookingServiceAsync.createBookingAsync(request);
        com.ticketing.dto.BookingResponse response2 = bookingServiceAsync.createBookingAsync(request);
        com.ticketing.dto.BookingResponse response3 = bookingServiceAsync.createBookingAsync(request);

        String requestId1 = response1.getPaymentReference();
        String requestId2 = response2.getPaymentReference();
        String requestId3 = response3.getPaymentReference();

        assertNotEquals(requestId1, requestId2);
        assertNotEquals(requestId2, requestId3);
        assertNotEquals(requestId1, requestId3);

        verify(eventProducer, times(3)).publishBookingRequest(any());
    }
}
