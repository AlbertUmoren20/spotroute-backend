package com.spotroute.dto.response;

import java.time.LocalDate;

public record RegisteredUserResponse(
        String id,
        String firstName,
        String lastName,
        String email,
        String phoneNumber,
        LocalDate dateOfBirth,
        String gender,
        String city,
        String profilePictureUrl) {
}
