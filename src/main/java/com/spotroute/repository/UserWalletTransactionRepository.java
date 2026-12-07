package com.spotroute.repository;

import com.spotroute.persistence.entity.UserWalletTransaction;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserWalletTransactionRepository extends JpaRepository<UserWalletTransaction, String> {
    List<UserWalletTransaction> findByWalletUserIdOrderByCreatedAtDesc(String userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from UserWalletTransaction t where t.reference = :reference and t.wallet.user.id = :userId")
    Optional<UserWalletTransaction> findByReferenceAndUserIdForUpdate(
            @Param("reference") String reference,
            @Param("userId") String userId);
}
