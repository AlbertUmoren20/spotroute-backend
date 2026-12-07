package com.spotroute.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AddEmergencyContactRequest {

    @NotBlank(message = "Full name is required")
    @Size(max = 150, message = "Full name must be at most 150 characters")
    private String fullName;

    @NotBlank(message = "Phone number is required")
    @Pattern(regexp = "^\\+?[0-9]{10,15}$", message = "Valid phone number required")
    private String phoneNumber;

    @NotBlank(message = "Relationship is required")
    @Size(max = 100, message = "Relationship must be at most 100 characters")
    private String relationship;
}
