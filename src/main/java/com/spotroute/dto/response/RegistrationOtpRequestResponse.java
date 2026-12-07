package com.spotroute.dto.response;

public record RegistrationOtpRequestResponse(String challengeId, int expiresIn, int resendAfter) {
}
