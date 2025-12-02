package com.ticketing.service;

import com.ticketing.dto.CreateEventRequest;
import com.ticketing.dto.EventResponse;
import com.ticketing.entity.Event;
import com.ticketing.exception.ResourceNotFoundException;
import com.ticketing.repository.EventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock
    private EventRepository eventRepository;

    @InjectMocks
    private EventService eventService;

    private Event testEvent;
    private CreateEventRequest createEventRequest;

    @BeforeEach
    void setUp() {
        testEvent = Event.builder()
                .id(1L)
                .name("Test Concert")
                .description("A great concert")
                .eventDate(LocalDateTime.now().plusDays(30))
                .venue("Test Arena")
                .totalSeats(1000)
                .availableSeats(1000)
                .ticketPrice(BigDecimal.valueOf(50.00))
                .createdAt(LocalDateTime.now())
                .build();

        createEventRequest = CreateEventRequest.builder()
                .name("Test Concert")
                .description("A great concert")
                .eventDate(LocalDateTime.now().plusDays(30))
                .venue("Test Arena")
                .totalSeats(1000)
                .ticketPrice(BigDecimal.valueOf(50.00))
                .build();
    }

    @Test
    void createEvent_Success() {
        when(eventRepository.save(any(Event.class))).thenReturn(testEvent);

        EventResponse response = eventService.createEvent(createEventRequest);

        assertNotNull(response);
        assertEquals("Test Concert", response.getName());
        assertEquals(1000, response.getTotalSeats());
        assertEquals(1000, response.getAvailableSeats());
        verify(eventRepository, times(1)).save(any(Event.class));
    }

    @Test
    void getEventById_Success() {
        when(eventRepository.findById(1L)).thenReturn(Optional.of(testEvent));

        EventResponse response = eventService.getEventById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals("Test Concert", response.getName());
    }

    @Test
    void getEventById_NotFound() {
        when(eventRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> {
            eventService.getEventById(999L);
        });
    }
}
