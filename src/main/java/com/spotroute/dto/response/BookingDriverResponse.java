package com.spotroute.dto.response;

import com.spotroute.persistence.entity.DriverProfile;

public record BookingDriverResponse(String id, String name, String avatarUrl) {

    public static BookingDriverResponse from(DriverProfile driver) {
        return new BookingDriverResponse(
                driver.getId(),
                driver.getUser().getFirstName() + " " + driver.getUser().getLastName(),
                driver.getUser().getProfilePicture());
    }
}
