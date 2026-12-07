package com.spotroute.core.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum BookingPaymentMethod {
    WALLET,
    CASH,
    TRANSFER;

    @JsonCreator
    public static BookingPaymentMethod fromValue(String value) {
        for (BookingPaymentMethod method : values()) {
            if (method.name().equalsIgnoreCase(value)) {
                return method;
            }
        }
        throw new IllegalArgumentException("Unsupported payment method");
    }
}
