package com.spotroute.dto.response;

import com.spotroute.persistence.entity.Stop;

public record BookingStopResponse(String id, String name) {

    public static BookingStopResponse from(Stop stop) {
        return new BookingStopResponse(stop.getId().toString(), stop.getName());
    }
}
