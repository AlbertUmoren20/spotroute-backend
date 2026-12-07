package com.spotroute.controller;

import com.spotroute.dto.request.BookingPaymentRequest;
import com.spotroute.dto.request.CancelBookingRequest;
import com.spotroute.dto.request.CreateBookingRequest;
import com.spotroute.dto.request.VerifyBookingPaymentRequest;
import com.spotroute.dto.response.ApiResponse;
import com.spotroute.dto.response.BookingCancellationResponse;
import com.spotroute.dto.response.BookingPaymentResponse;
import com.spotroute.dto.response.BookingResponse;
import com.spotroute.dto.response.PagedBookingsResponse;
import com.spotroute.service.BookingPaymentService;
import com.spotroute.service.BookingService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/v1/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;
    private final BookingPaymentService bookingPaymentService;

    @PostMapping
    @Operation(summary = "Create a booking for a scheduled ride")
    public ResponseEntity<ApiResponse<BookingResponse>> createBooking(
            @Valid @RequestBody CreateBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Booking created", bookingService.createBooking(request)));
    }

    @GetMapping
    @Operation(summary = "List the signed-in user's bookings")
    public ResponseEntity<ApiResponse<PagedBookingsResponse>> getMyBookings(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.getUserBookings(status, page, limit)));
    }

    @GetMapping("/user/me")
    @Operation(summary = "List the signed-in user's bookings (legacy path)")
    public ResponseEntity<ApiResponse<PagedBookingsResponse>> getMyBookingsLegacy(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.getUserBookings(status, page, limit)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a booking with trip and payment details")
    public ResponseEntity<ApiResponse<BookingResponse>> getBooking(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.ok(bookingService.getBooking(id)));
    }

    @PostMapping("/{bookingId}/payments")
    @Operation(summary = "Pay for a booking")
    public ResponseEntity<ApiResponse<BookingPaymentResponse>> pay(
            @PathVariable String bookingId,
            @Valid @RequestBody BookingPaymentRequest request) {
        BookingPaymentResponse payment = bookingPaymentService.pay(bookingId, request);
        return ResponseEntity.ok(ApiResponse.ok(
                payment.payment().status().equals("pending")
                        ? "Transfer payment initiated"
                        : payment.payment().status().equals("pay_on_ride")
                        ? "Booking confirmed; payment is due on ride"
                        : "Payment completed",
                payment));
    }

    @PostMapping("/{bookingId}/payments/verify")
    @Operation(summary = "Verify a pending booking transfer payment")
    public ResponseEntity<ApiResponse<BookingPaymentResponse>> verifyTransfer(
            @PathVariable String bookingId,
            @Valid @RequestBody VerifyBookingPaymentRequest request) {
        BookingPaymentResponse payment = bookingPaymentService.verifyTransfer(bookingId, request);
        return ResponseEntity.ok(ApiResponse.ok(
                payment.payment().status().equals("paid")
                        ? "Payment completed"
                        : "Payment verification completed; payment was not successful",
                payment));
    }

    @PostMapping("/{bookingId}/cancel")
    @Operation(summary = "Cancel an unpaid booking")
    public ResponseEntity<ApiResponse<BookingCancellationResponse>> cancelBooking(
            @PathVariable String bookingId,
            @Valid @RequestBody(required = false) CancelBookingRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Booking cancelled",
                bookingService.cancelBooking(
                        bookingId,
                        request == null ? new CancelBookingRequest() : request)));
    }
}
