package com.spotroute.dto.response;

public record RegistrationOtpVerificationResponse(String verificationToken, String phoneNumber, boolean verified) {
}
