package com.spotroute.dto.response;

import com.spotroute.persistence.entity.User;

import java.time.LocalDate;
import java.util.Locale;

public record RiderProfileResponse(
        String id,
        String firstName,
        String lastName,
        String email,
        String phoneNumber,
        LocalDate dateOfBirth,
        String gender,
        String city,
        String referralSource,
        String profilePictureUrl) {

    public static RiderProfileResponse from(User user) {
        return new RiderProfileResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getPhone(),
                user.getDateOfBirth(),
                user.getGender() == null ? null : user.getGender().name().toLowerCase(Locale.ROOT),
                user.getCity(),
                referralSource(user),
                user.getProfilePicture());
    }

    private static String referralSource(User user) {
        if (user.getSource() == null) {
            return null;
        }
        return switch (user.getSource()) {
            case SocialMedia -> "social";
            case Friends -> "friends";
            case Ads -> "ads";
        };
    }
}
