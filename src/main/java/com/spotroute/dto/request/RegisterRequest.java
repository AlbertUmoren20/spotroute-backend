package com.spotroute.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.spotroute.core.enums.Gender;
import com.spotroute.core.enums.Role;
import com.spotroute.core.enums.Source;
import com.spotroute.persistence.entity.Booking;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class RegisterRequest {

    @NotBlank(message = "First name is required")
    private String firstName;

    @NotBlank(message = "Last name is required")
    private String lastName;

    @Email(message = "Valid email required")
    @NotBlank(message = "Email is required")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 6, message = "Password must be at least 6 characters")
    private String password;

    @NotBlank(message = "Phone verification token is required")
    private String verificationToken;

    @NotBlank(message = "city is required")
    private String city;

    @Past(message = "Date of birth must be in the past")
    private LocalDate dateOfBirth;

    @NotNull(message = "Gender is required")
    private Gender gender;

    @NotBlank(message = "Phone is required")
    @Pattern(regexp = "^\\+?[0-9]{10,15}$", message = "Valid phone number required")
    @JsonAlias("phoneNumber")
    private String phone;

    //how did you hear about us
    @NotNull(message = "Source is required")
    @JsonAlias("referralSource")
    private Source source;

    @Size(max = 7_000_000, message = "Profile picture data is too large")
    @JsonAlias("profilePictureUrl")
    private String profilePicture;

//    @NotNull(message = "Role is required (USER or DRIVER)")
//    private Role role;
//
//    // Driver-only fields (required when role = DRIVER)
//    private String carModel;
//    private String carPlate;
//    private String carColor;
}
