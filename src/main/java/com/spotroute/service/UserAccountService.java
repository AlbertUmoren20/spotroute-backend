package com.spotroute.service;

import com.spotroute.dto.request.AddEmergencyContactRequest;
import com.spotroute.dto.request.UpdateRiderProfileRequest;
import com.spotroute.dto.response.EmergencyContactResponse;
import com.spotroute.dto.response.RiderProfileResponse;
import com.spotroute.dto.response.UserAccountResponse;
import com.spotroute.exception.BadRequestException;
import com.spotroute.persistence.entity.EmergencyContact;
import com.spotroute.persistence.entity.User;
import com.spotroute.repository.EmergencyContactRepository;
import com.spotroute.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class UserAccountService {

    private final EmergencyContactRepository emergencyContactRepository;
    private final UserRepository userRepository;
    private final UserWalletService walletService;

    @Value("${app.support.whatsapp:}")
    private String supportWhatsapp;

    @Value("${app.support.email:}")
    private String supportEmail;

    @Value("${app.support.instagram:}")
    private String supportInstagram;

    @Transactional
    public UserAccountResponse getAccount(User user) {
        EmergencyContact contact = emergencyContactRepository.findByUserId(user.getId()).orElse(null);
        return UserAccountResponse.builder()
                .profile(UserAccountResponse.Profile.builder()
                        .id(user.getId())
                        .firstName(user.getFirstName())
                        .lastName(user.getLastName())
                        .email(user.getEmail())
                        .phone(user.getPhone())
                        .city(user.getCity())
                        .dateOfBirth(user.getDateOfBirth())
                        .gender(user.getGender())
                        .profilePicture(user.getProfilePicture())
                        .phoneVerified(user.isPhoneVerified())
                        .createdAt(user.getCreatedAt())
                        .build())
                .support(UserAccountResponse.Support.builder()
                        .whatsapp(supportWhatsapp)
                        .email(supportEmail)
                        .instagram(supportInstagram)
                        .build())
                .suggestedRoutes("")
                .emergencyContact(contact == null ? null : EmergencyContactResponse.from(contact))
                .wallet(walletService.getWallet(user))
                .build();
    }

    @Transactional
    public RiderProfileResponse updateProfile(User user, UpdateRiderProfileRequest request) {
        boolean hasUpdates = request.getFirstName() != null
                || request.getLastName() != null
                || request.getDateOfBirth() != null
                || request.getGender() != null
                || request.getCity() != null
                || request.getReferralSource() != null
                || request.getProfilePictureUrl() != null;
        if (!hasUpdates) {
            throw new BadRequestException("At least one profile field must be provided");
        }

        if (request.getFirstName() != null) {
            user.setFirstName(request.getFirstName().trim());
        }
        if (request.getLastName() != null) {
            user.setLastName(request.getLastName().trim());
        }
        if (request.getDateOfBirth() != null) {
            user.setDateOfBirth(request.getDateOfBirth());
        }
        if (request.getGender() != null) {
            user.setGender(request.getGender());
        }
        if (request.getCity() != null) {
            user.setCity(request.getCity().trim());
        }
        if (request.getReferralSource() != null) {
            user.setSource(request.getReferralSource());
        }
        if (request.getProfilePictureUrl() != null) {
            user.setProfilePicture(request.getProfilePictureUrl().trim());
        }

        return RiderProfileResponse.from(userRepository.save(user));
    }

    private String toReferralSource(User user) {
        if (user.getSource() == null) {
            return null;
        }
        return switch (user.getSource()) {
            case SocialMedia -> "social";
            case Friends -> "friends";
            case Ads -> "ads";
        };
    }

    @Transactional
    public EmergencyContactResponse saveEmergencyContact(User user, AddEmergencyContactRequest request) {
        EmergencyContact contact = emergencyContactRepository.findByUserId(user.getId())
                .orElseGet(() -> EmergencyContact.builder().user(user).build());
        contact.setFullName(request.getFullName().trim());
        contact.setPhoneNumber(request.getPhoneNumber().trim());
        contact.setRelationship(request.getRelationship().trim());
        return EmergencyContactResponse.from(emergencyContactRepository.save(contact));
    }
}
