package com.spotroute.dto.response;

import java.math.BigDecimal;

public record BookingPaymentResponse(
        String bookingId,
        String bookingStatus,
        BookingPaymentDetailsResponse payment,
        BigDecimal walletBalance) {
}
