package com.spotroute.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CancelBookingRequest {

    @Size(max = 500, message = "Cancellation reason must be at most 500 characters")
    private String reason;
}
