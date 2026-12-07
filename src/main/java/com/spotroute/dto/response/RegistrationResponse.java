package com.spotroute.dto.response;

public record RegistrationResponse(
        String token,
        String refreshToken,
        Long expireIn,
        RegisteredUserResponse user) {
}
