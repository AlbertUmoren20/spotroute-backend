package com.spotroute.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.UUID;

@Data
public class CreateBookingRequest {

        @NotNull(message = "Ride ID is required")
        private UUID rideId;

        @NotNull(message = "Route ID is required")
        private Long routeId;

        @NotNull(message = "Pickup stop is required")
        private UUID pickupStopId;

        @NotNull(message = "Destination stop is required")
        @JsonAlias("dropoffStopId")
        private UUID destinationStopId;

        @Min(value = 1, message = "Seat count must be at least 1")
        @JsonAlias("seats")
        private int seatCount;
}
