package com.spotroute.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VerifyRegistrationOtpRequest {

    @NotBlank(message = "Challenge ID is required")
    private String challengeId;

    @NotBlank(message = "Phone number is required")
    @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "Phone number must be in E.164 format")
    private String phoneNumber;

    @NotBlank(message = "Verification code is required")
    @Pattern(regexp = "^\\d{4,10}$", message = "Verification code must contain 4 to 10 digits")
    private String code;
}
