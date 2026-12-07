package com.spotroute.service;

import com.spotroute.Properties.JwtProperties;
import com.spotroute.core.enums.Role;
import com.spotroute.core.enums.Status;
import com.spotroute.core.exceptions.CustomException;
import com.spotroute.dto.request.*;
import com.spotroute.dto.response.AuthResponse;
import com.spotroute.dto.response.DriverProfileResponse;
import com.spotroute.dto.response.RegisteredUserResponse;
import com.spotroute.dto.response.RegistrationOtpRequestResponse;
import com.spotroute.dto.response.RegistrationOtpVerificationResponse;
import com.spotroute.dto.response.RegistrationResponse;
import com.spotroute.persistence.entity.DriverProfile;
import com.spotroute.persistence.entity.RegistrationOtpChallenge;
import com.spotroute.persistence.entity.User;
import com.spotroute.exception.BadRequestException;
import com.spotroute.persistence.token.RefreshToken;
import com.spotroute.repository.DriverProfileRepository;
import com.spotroute.repository.RegistrationOtpChallengeRepository;
import com.spotroute.repository.RefreshTokenRepository;
import com.spotroute.repository.UserRepository;
import com.spotroute.util.AppUtil;
import com.spotroute.util.JwtUtil;
import com.spotroute.util.SecurityUtil;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;


@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AuthenticationManager authenticationManager;
    private final JwtProperties jwtProperties;
    private final RefreshTokenRepository refreshTokenRepository;
    private final TokenBlacklistService tokenBlacklistService;
    private final RegistrationOtpChallengeRepository registrationOtpChallengeRepository;
    private final TwilioVerifyService twilioVerifyService;

    private static final int PHONE_OTP_LIFETIME_MINUTES = 10;
    private static final int REGISTRATION_OTP_LIFETIME_SECONDS = 300;
    private static final int REGISTRATION_OTP_RESEND_SECONDS = 60;
    private static final int REGISTRATION_TOKEN_LIFETIME_MINUTES = 15;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Transactional
    public RegistrationResponse register(RegisterRequest req) {
        if (userRepository.existsByEmail(req.getEmail())) {
            throw new BadRequestException("Email is already in use");
        }
        if (userRepository.existsByPhone(req.getPhone())) {
            throw new BadRequestException("Phone number is already registered");
        }
        RegistrationOtpChallenge challenge = registrationOtpChallengeRepository
                .findTopByPhoneNumberAndVerifiedTrueOrderByCreatedAtDesc(req.getPhone())
                .orElseThrow(() -> new BadRequestException("Phone number has not been verified"));
        if (challenge.getVerificationTokenExpiresAt() == null
                || !challenge.getVerificationTokenExpiresAt().isAfter(LocalDateTime.now())
                || !passwordEncoder.matches(req.getVerificationToken(), challenge.getVerificationTokenHash())) {
            throw new BadRequestException("Phone verification has expired or is invalid");
        }

        User user = User.builder()
                .firstName(req.getFirstName())
                .lastName(req.getLastName())
                .email(req.getEmail())
                .dateOfBirth(req.getDateOfBirth())
                .gender(req.getGender())
                .city(req.getCity())
                .password(passwordEncoder.encode(req.getPassword()))
                .phone(req.getPhone())
                .phoneVerified(true)
                .profilePicture(req.getProfilePicture())
                .source(req.getSource())
                .status(Status.ACTIVE)
                .build();
        userRepository.save(user);

        String refreshTokenValue = jwtUtil.generateRefreshToken(user);
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setToken(refreshTokenValue);
        refreshToken.setUser(user);
        refreshToken.setExpiryDate(Instant.now().plusMillis(jwtProperties.getRefreshExpiration()));
        refreshTokenRepository.save(refreshToken);
        registrationOtpChallengeRepository.delete(challenge);

        return new RegistrationResponse(
                jwtUtil.generateToken(user),
                refreshTokenValue,
                jwtProperties.getExpiration() / 1_000,
                new RegisteredUserResponse(
                        user.getId(),
                        user.getFirstName(),
                        user.getLastName(),
                        user.getEmail(),
                        user.getPhone(),
                        user.getDateOfBirth(),
                        user.getGender() == null ? null : user.getGender().name().toLowerCase(Locale.ROOT),
                        user.getCity(),
                        user.getProfilePicture()));
    }

    public void requestPhoneVerificationOtp() {
        User user = SecurityUtil.getLoggedInUserFromContext();
        if (user == null) {
            throw new CustomException("Authenticated user not found", HttpStatus.UNAUTHORIZED);
        }
        if (user.getPhone() == null || user.getPhone().isBlank()) {
            throw new CustomException("User does not have a phone number", HttpStatus.BAD_REQUEST);
        }

        String otp = String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000));
        user.setPhoneVerificationOtp(otp);
        user.setPhoneVerificationOtpExpiry(LocalDateTime.now().plusMinutes(PHONE_OTP_LIFETIME_MINUTES));
        userRepository.save(user);

        // smsNotificationService.sendOtp(user.getPhone(), otp);
    }

    public void verifyPhoneOtp(User user, String otp) {
        if (user == null) {
            throw new CustomException("Authenticated user not found", HttpStatus.UNAUTHORIZED);
        }
        LocalDateTime expiry = user.getPhoneVerificationOtpExpiry();
        if (user.getPhoneVerificationOtp() == null || expiry == null
                || !expiry.isAfter(LocalDateTime.now())) {
            throw new CustomException("Phone verification code is missing or expired", HttpStatus.BAD_REQUEST);
        }
        if (!user.getPhoneVerificationOtp().equals(otp)) {
            throw new CustomException("Invalid phone verification code", HttpStatus.BAD_REQUEST);
        }

        user.setPhoneVerified(true);
        user.setPhoneVerificationOtp(null);
        user.setPhoneVerificationOtpExpiry(null);
        userRepository.save(user);
    }

    @Transactional
    public RegistrationOtpRequestResponse requestRegistrationOtp(String phoneNumber) {
        if (userRepository.existsByPhone(phoneNumber)) {
            throw new BadRequestException("Phone number is already registered");
        }

        LocalDateTime now = LocalDateTime.now();
        registrationOtpChallengeRepository.deleteByVerifiedFalseAndExpiresAtBefore(now);
        registrationOtpChallengeRepository.deleteByVerifiedTrueAndVerificationTokenExpiresAtBefore(now);
        registrationOtpChallengeRepository.findTopByPhoneNumberOrderByCreatedAtDesc(phoneNumber)
                .filter(challenge -> challenge.getResendAfter().isAfter(now))
                .ifPresent(challenge -> {
                    throw new CustomException("Please wait before requesting another code", HttpStatus.TOO_MANY_REQUESTS);
                });

        twilioVerifyService.requestVerification(phoneNumber);
        registrationOtpChallengeRepository.deleteByPhoneNumber(phoneNumber);

        RegistrationOtpChallenge challenge = new RegistrationOtpChallenge();
        challenge.setId(UUID.randomUUID().toString());
        challenge.setPhoneNumber(phoneNumber);
        challenge.setCreatedAt(now);
        challenge.setExpiresAt(now.plusSeconds(REGISTRATION_OTP_LIFETIME_SECONDS));
        challenge.setResendAfter(now.plusSeconds(REGISTRATION_OTP_RESEND_SECONDS));
        challenge.setVerified(false);
        registrationOtpChallengeRepository.save(challenge);

        return new RegistrationOtpRequestResponse(
                challenge.getId(),
                REGISTRATION_OTP_LIFETIME_SECONDS,
                REGISTRATION_OTP_RESEND_SECONDS);
    }

    @Transactional
    public RegistrationOtpVerificationResponse verifyRegistrationOtp(
            String challengeId,
            String phoneNumber,
            String code) {
        LocalDateTime now = LocalDateTime.now();

        RegistrationOtpChallenge challenge = registrationOtpChallengeRepository.findById(challengeId)
                .orElseThrow(() -> new BadRequestException("Verification challenge not found"));

        if (!challenge.getPhoneNumber().equals(phoneNumber)) {
            throw new BadRequestException("Verification challenge does not match phone number");
        }

        if (challenge.isVerified()) {
            throw new BadRequestException("Verification challenge has already been used");
        }

        if (challenge.getExpiresAt() == null || !challenge.getExpiresAt().isAfter(now)) {
            throw new BadRequestException("Verification code has expired");
        }

        if (!twilioVerifyService.verifyCode(phoneNumber, code)) {
            throw new BadRequestException("Invalid verification code");
        }

        String verificationToken = UUID.randomUUID().toString();

        challenge.setVerified(true);
        challenge.setVerificationTokenHash(passwordEncoder.encode(verificationToken));
        challenge.setVerificationTokenExpiresAt(now.plusMinutes(REGISTRATION_TOKEN_LIFETIME_MINUTES));
        registrationOtpChallengeRepository.save(challenge);

        return new RegistrationOtpVerificationResponse(verificationToken, phoneNumber, true);
    }


    public AuthResponse login(LoginRequest req) {
        User user = userRepository.findByEmail(req.getEmail())
                .orElseThrow(() -> new BadRequestException("Invalid credentials!"));

        if(!passwordEncoder.matches(req.getPassword(), user.getPassword())){
            log.info("Failed login attempt" + req.getEmail(), user);
            throw new BadRequestException ("Invalid credentials!");
        }
        if(user.getStatus() != Status.ACTIVE){
            throw new BadRequestException("User is disabled");
        }

        String token = jwtUtil.generateToken(user);
        String refreshTokenStr = jwtUtil.generateRefreshToken(user);

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setToken(refreshTokenStr);
        refreshToken.setUser(user);
        refreshToken.setExpiryDate(Instant.now().plusMillis(jwtProperties.getRefreshExpiration()));
        refreshTokenRepository.save(refreshToken);

//        log.info("Logged in successfully " + user.getFirstName());
        return new AuthResponse (token, refreshTokenStr, jwtProperties.getRefreshExpiration());

    }

    public AuthResponse refreshToken(RefreshRequest req){
        var opt = refreshTokenRepository.findByToken(req.getRefreshToken()).orElseThrow(()->new RuntimeException("Invalid refresh token"));
        if(opt.isRevoked() || opt.getExpiryDate().isBefore(Instant.now())){
            throw new CustomException("Refresh token invalid or expired", HttpStatus.BAD_REQUEST);
        }
        User user = opt.getUser();
        if (user == null) {
            throw new CustomException("User not found", HttpStatus.NOT_FOUND);
        }
        if (user.getStatus() != Status.ACTIVE) {
            throw new CustomException("User account is deactivated", HttpStatus.FORBIDDEN);
        }

        invalidateRefreshToken(req.getRefreshToken());
        String accessToken = jwtUtil.generateToken(user);
        String refreshTokenStr = jwtUtil.generateRefreshToken(user);
        opt.setToken(refreshTokenStr);
        opt.setExpiryDate(Instant.now().plusMillis(jwtProperties.getRefreshExpiration()));
        refreshTokenRepository.save(opt);

        return new AuthResponse(accessToken,refreshTokenStr,jwtProperties.getRefreshExpiration() );
    }

    public void logout(LogoutRequest req, String accessToken) {
        invalidateRefreshToken(req.getRefreshToken());
        if (accessToken != null && !accessToken.isBlank()) {
            try {
                tokenBlacklistService.blacklist(accessToken, jwtUtil.extractExpiration(accessToken));
            } catch (Exception e) {
                log.warn("Could not blacklist access token on logout: {}", e.getMessage());
            }
        }
        log.info("Logged out successfully");
    }

    private void invalidateRefreshToken(String token) {
        refreshTokenRepository.findByToken(token).ifPresent(rt -> {
            rt.setRevoked(true);
            refreshTokenRepository.save(rt);
        });
    }

    public void changePassword(User loggedInUser, ChangePasswordRequest changePasswordRequest) throws Exception {
        if (loggedInUser == null) {
            throw new BadRequestException("Authenticated User not found");
        }
        if (!passwordEncoder.matches(changePasswordRequest.getOldPassword(), loggedInUser.getPassword())) {
            throw new BadRequestException("Old password is incorrect");
        }
        if (changePasswordRequest.getNewPassword().equals(changePasswordRequest.getOldPassword())) {
            throw new BadRequestException("New password cannot be the same as old password");
        }
        loggedInUser.setPassword(passwordEncoder.encode(changePasswordRequest.getNewPassword()));
        userRepository.save(loggedInUser);
    }



    public void initiatePasswordReset(String email) throws IOException {
        String token = AppUtil.generateVerificationCode();
        Date expirationTime = new Date(System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(10));
        User user = userRepository.findByEmail(email).orElseThrow(() -> {
            log.warn("User not found for email: {}", email);
            return new CustomException("Password reset instructions have been sent to the provided email address.", HttpStatus.OK);
        });
        user.setPasswordResetExpiryDate(expirationTime);
        user.setPasswordResetStr(token);
        userRepository.save(user);

        // GENERATE RESET TOKEN AND SEND AN EMAIL
//        String url = "/reset-password?token=" + token;
//        String link = "<a href=" + url + ">RESET PASSWORD</a>";
//        String body = "Kindly click on the below link to reset your password.<br> " +
//                "<b>Link</b> : " + link + "<br>";
//
//        mailNotificationService.sendEmail("RESET PASSWORD", user.getEmail(), user.getFirstName(), body);
    }

    public void validateResetToken(String resetPasswordToken) throws IOException {
        User user = userRepository.findByPasswordResetStr(resetPasswordToken)
                .orElseThrow(() -> new CustomException("Invalid reset token", HttpStatus.BAD_REQUEST));

        if (user.getPasswordResetExpiryDate().compareTo(new Date()) < 0) {
            throw new CustomException("The reset link has expired", HttpStatus.BAD_REQUEST);
        }
    }



    public void resetPassword(ResetPasswordRequest resetPasswordRequest) throws IOException {
        User user = userRepository.findByPasswordResetStr(resetPasswordRequest.getResetString())
                .orElseThrow(() -> new CustomException("Invalid reset token", HttpStatus.BAD_REQUEST));

        if (passwordEncoder.matches(resetPasswordRequest.getNewPassword(), user.getPassword())) {
            throw new CustomException("Password still in use", HttpStatus.BAD_REQUEST);
        }
        if (user.getPasswordResetExpiryDate().compareTo(new Date()) >= 0) {
            user.setPassword(passwordEncoder.encode(resetPasswordRequest.getNewPassword()));
        } else {
            throw new CustomException("The reset link has expired", HttpStatus.BAD_REQUEST);
        }
        user.setPasswordResetStr(null);
        user.setPasswordResetExpiryDate(null);
        userRepository.save(user);
    }
}


//    public AuthResponse getMe(String email) {
//        User user = userRepository.findByEmail(email)
//                .orElseThrow(() -> new BadRequestException("User not found"));
//
//        DriverProfile driverProfile = null;
//        if (user.getRole() == Role.DRIVER) {
//            driverProfile = driverProfileRepository.findByUserId(user.getId()).orElse(null);
//        }
//
//        return buildAuthResponse(null, refreshTokenStr, user, driverProfile);
//    }
