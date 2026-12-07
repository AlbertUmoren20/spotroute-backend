package com.spotroute.dto.response;

import com.spotroute.core.enums.Gender;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class UserAccountResponse {
    private Profile profile;
    private Support support;
    private String suggestedRoutes;
    private EmergencyContactResponse emergencyContact;
    private WalletResponse wallet;

    @Data
    @Builder
    public static class Profile {
        private String id;
        private String firstName;
        private String lastName;
        private String email;
        private String phone;
        private String city;
        private LocalDate dateOfBirth;
        private Gender gender;
        private String profilePicture;
        private boolean phoneVerified;
        private LocalDateTime createdAt;
    }

    @Data
    @Builder
    public static class Support {
        private String whatsapp;
        private String email;
        private String instagram;
    }
}
