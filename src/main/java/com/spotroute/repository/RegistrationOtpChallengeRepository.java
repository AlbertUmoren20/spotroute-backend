package com.spotroute.repository;

import com.spotroute.persistence.entity.RegistrationOtpChallenge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface RegistrationOtpChallengeRepository extends JpaRepository<RegistrationOtpChallenge, String> {
    Optional<RegistrationOtpChallenge> findTopByPhoneNumberOrderByCreatedAtDesc(String phoneNumber);

    Optional<RegistrationOtpChallenge> findTopByPhoneNumberAndVerifiedTrueOrderByCreatedAtDesc(String phoneNumber);

    void deleteByPhoneNumber(String phoneNumber);

    void deleteByVerifiedFalseAndExpiresAtBefore(LocalDateTime now);

    void deleteByVerifiedTrueAndVerificationTokenExpiresAtBefore(LocalDateTime now);
}
