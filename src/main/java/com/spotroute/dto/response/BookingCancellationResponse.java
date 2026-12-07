package com.spotroute.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record BookingCancellationResponse(
        String bookingId,
        String status,
        LocalDateTime cancelledAt,
        BigDecimal refundAmount,
        BigDecimal cancellationFee,
        String currency) {
}
