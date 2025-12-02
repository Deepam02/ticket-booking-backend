package com.ticketing.controller;

import com.ticketing.dto.BookingResponse;
import com.ticketing.dto.CreateBookingRequest;
import com.ticketing.service.BookingServiceAsync;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for booking management with async Kafka-based processing.
 */
@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingServiceAsync bookingService;

    @PostMapping
    public ResponseEntity<BookingResponse> createBooking(@Valid @RequestBody CreateBookingRequest request) {
        BookingResponse response = bookingService.createBookingAsync(request);
        return new ResponseEntity<>(response, HttpStatus.ACCEPTED);  // 202 Accepted for async processing
    }

    @GetMapping("/{id}")
    public ResponseEntity<BookingResponse> getBookingById(@PathVariable Long id) {
        BookingResponse response = bookingService.getBookingById(id);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<List<BookingResponse>> getBookingsByUserId(@PathVariable Long userId) {
        List<BookingResponse> responses = bookingService.getBookingsByUserId(userId);
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/event/{eventId}")
    public ResponseEntity<List<BookingResponse>> getBookingsByEventId(@PathVariable Long eventId) {
        List<BookingResponse> responses = bookingService.getBookingsByEventId(eventId);
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/request/{requestId}")
    public ResponseEntity<BookingResponse> getBookingByRequestId(@PathVariable String requestId) {
        BookingResponse response = bookingService.getBookingByRequestId(requestId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<BookingResponse> cancelBooking(
            @PathVariable Long id,
            @RequestParam(required = false, defaultValue = "User cancelled") String reason) {
        BookingResponse response = bookingService.cancelBooking(id, reason);
        return ResponseEntity.ok(response);
    }
}
