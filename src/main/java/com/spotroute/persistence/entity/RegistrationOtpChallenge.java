package com.spotroute.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "registration_otp_challenges")
@Getter
@Setter
@NoArgsConstructor
public class RegistrationOtpChallenge {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false)
    private String phoneNumber;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @Column(nullable = false)
    private LocalDateTime resendAfter;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private boolean verified;

    @Column(length = 100)
    private String verificationTokenHash;

    private LocalDateTime verificationTokenExpiresAt;
}
