package com.spotroute.repository;

import com.spotroute.persistence.entity.EmergencyContact;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EmergencyContactRepository extends JpaRepository<EmergencyContact, String> {
    Optional<EmergencyContact> findByUserId(String userId);
}
