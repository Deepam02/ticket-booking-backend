package com.ticketing.controller;

import com.ticketing.dto.BookingResponse;
import com.ticketing.dto.PaymentRequest;
import com.ticketing.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for payment processing.
 */
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/process")
    public ResponseEntity<BookingResponse> processPayment(@Valid @RequestBody PaymentRequest request) {
        BookingResponse response = paymentService.processPayment(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/confirm/{bookingId}")
    public ResponseEntity<BookingResponse> confirmPayment(
            @PathVariable Long bookingId,
            @RequestParam String paymentReference) {
        BookingResponse response = paymentService.confirmPayment(bookingId, paymentReference);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/fail/{bookingId}")
    public ResponseEntity<BookingResponse> failPayment(
            @PathVariable Long bookingId,
            @RequestParam String reason) {
        BookingResponse response = paymentService.failPayment(bookingId, reason);
        return ResponseEntity.ok(response);
    }
}
