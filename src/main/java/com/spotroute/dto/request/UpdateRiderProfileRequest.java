package com.spotroute.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.spotroute.core.enums.Gender;
import com.spotroute.core.enums.Source;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class UpdateRiderProfileRequest {

    @Pattern(regexp = ".*\\S.*", message = "First name must not be blank")
    @Size(max = 100, message = "First name must be at most 100 characters")
    private String firstName;

    @Pattern(regexp = ".*\\S.*", message = "Last name must not be blank")
    @Size(max = 100, message = "Last name must be at most 100 characters")
    private String lastName;

    @Past(message = "Date of birth must be in the past")
    private LocalDate dateOfBirth;

    private Gender gender;

    @Pattern(regexp = ".*\\S.*", message = "City must not be blank")
    @Size(max = 100, message = "City must be at most 100 characters")
    private String city;

    @JsonAlias("source")
    private Source referralSource;

    @JsonAlias("profilePicture")
    @Size(max = 7_000_000, message = "Profile picture data is too large")
    private String profilePictureUrl;
}
