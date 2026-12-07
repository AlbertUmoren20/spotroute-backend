package com.spotroute.repository;

import com.spotroute.persistence.entity.Booking;
import com.spotroute.core.enums.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, String> {
    List<Booking> findByUserIdOrderByCreatedAtDesc(String userId);

    Page<Booking> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);

    Page<Booking> findByUserIdAndStatusOrderByCreatedAtDesc(String userId, BookingStatus status, Pageable pageable);

    @Query("""
            select b from Booking b
            where b.user.id = :userId
              and b.status in (:pending, :confirmed)
              and b.ride.departureTime >= :now
            order by b.createdAt desc
            """)
    Page<Booking> findUpcomingByUserId(
            @Param("userId") String userId,
            @Param("pending") BookingStatus pending,
            @Param("confirmed") BookingStatus confirmed,
            @Param("now") LocalDateTime now,
            Pageable pageable);

    Optional<Booking> findByIdAndUserId(String bookingId, String userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id and b.user.id = :userId")
    Optional<Booking> findByIdAndUserIdForUpdate(@Param("id") String id, @Param("userId") String userId);
}
