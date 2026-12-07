package com.spotroute.dto.response;

import com.spotroute.persistence.entity.BookingPayment;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Locale;

public record BookingPaymentDetailsResponse(
        String id,
        String method,
        String status,
        BigDecimal amount,
        String currency,
        LocalDateTime paidAt,
        String paymentReference,
        String paymentLink) {

    public static BookingPaymentDetailsResponse from(BookingPayment payment) {
        return new BookingPaymentDetailsResponse(
                payment.getId(),
                payment.getMethod().name().toLowerCase(Locale.ROOT),
                payment.getStatus().name().toLowerCase(Locale.ROOT),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getPaidAt(),
                payment.getReference(),
                payment.getPaymentLink());
    }
}
