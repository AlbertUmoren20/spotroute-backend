package com.spotroute.dto.request;

import com.spotroute.core.enums.BookingPaymentMethod;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BookingPaymentRequest {

    @NotNull(message = "Payment method is required")
    private BookingPaymentMethod paymentMethod;

    private String redirectUrl;
}
