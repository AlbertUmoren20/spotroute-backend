package com.spotroute.repository;

import com.spotroute.persistence.entity.BookingPayment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface BookingPaymentRepository extends JpaRepository<BookingPayment, String> {

    Optional<BookingPayment> findByBookingId(String bookingId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from BookingPayment p where p.booking.id = :bookingId")
    Optional<BookingPayment> findByBookingIdForUpdate(@Param("bookingId") String bookingId);
}
