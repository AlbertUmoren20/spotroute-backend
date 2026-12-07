package com.spotroute.dto.response;

import com.spotroute.persistence.entity.Booking;
import com.spotroute.persistence.entity.BookingPayment;
import com.spotroute.core.enums.BookingStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Locale;

public record BookingResponse(
        String id,
        String userId,
        String status,
        String routeId,
        String origin,
        String destination,
        BookingStopResponse pickupStop,
        BookingStopResponse dropoffStop,
        int seats,
        BigDecimal pricePerSeat,
        BigDecimal totalAmount,
        String currency,
        String paymentMethod,
        LocalDateTime departureTime,
        LocalDateTime createdAt,
        BookingDriverResponse driver,
        BookingPaymentDetailsResponse payment,
        RideResponse ride,
        int seatCount,
        BookingStopResponse destinationStop) {

    public static BookingResponse from(Booking booking, BookingPayment payment) {
        return new BookingResponse(
                booking.getId(),
                booking.getUser().getId(),
                bookingStatus(booking.getStatus()),
                String.valueOf(booking.getRide().getRoute().getId()),
                booking.getRide().getRoute().getOrigin(),
                booking.getRide().getRoute().getDestination(),
                BookingStopResponse.from(booking.getPickupStop()),
                BookingStopResponse.from(booking.getDestinationStop()),
                booking.getSeatCount(),
                booking.getRide().getRoute().getPricePerSeat(),
                booking.getTotalAmount(),
                "NGN",
                payment == null ? null : payment.getMethod().name().toLowerCase(Locale.ROOT),
                booking.getRide().getDepartureTime(),
                booking.getCreatedAt(),
                BookingDriverResponse.from(booking.getRide().getDriver()),
                payment == null ? null : BookingPaymentDetailsResponse.from(payment),
                RideResponse.from(booking.getRide()),
                booking.getSeatCount(),
                BookingStopResponse.from(booking.getDestinationStop()));
    }

    private static String bookingStatus(BookingStatus status) {
        if (status == BookingStatus.PENDING) {
            return "pending_payment";
        }
        return status.name().toLowerCase(Locale.ROOT);
    }
}
