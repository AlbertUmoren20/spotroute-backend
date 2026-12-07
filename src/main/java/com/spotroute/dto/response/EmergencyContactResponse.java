package com.spotroute.dto.response;

import com.spotroute.persistence.entity.EmergencyContact;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class EmergencyContactResponse {
    private String fullName;
    private String phoneNumber;
    private String relationship;

    public static EmergencyContactResponse from(EmergencyContact contact) {
        return EmergencyContactResponse.builder()
                .fullName(contact.getFullName())
                .phoneNumber(contact.getPhoneNumber())
                .relationship(contact.getRelationship())
                .build();
    }
}
