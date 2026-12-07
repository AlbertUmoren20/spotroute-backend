package com.spotroute.service;

import com.spotroute.core.enums.BookingStatus;
import com.spotroute.core.enums.BookingPaymentStatus;
import com.spotroute.core.enums.RideStatus;
import com.spotroute.dto.request.CreateBookingRequest;
import com.spotroute.dto.request.CancelBookingRequest;
import com.spotroute.dto.response.BookingCancellationResponse;
import com.spotroute.dto.response.BookingResponse;
import com.spotroute.dto.response.PagedBookingsResponse;
import com.spotroute.exception.BadRequestException;
import com.spotroute.exception.ResourceNotFoundException;
import com.spotroute.persistence.entity.Booking;
import com.spotroute.persistence.entity.BookingPayment;
import com.spotroute.persistence.entity.Ride;
import com.spotroute.persistence.entity.Stop;
import com.spotroute.persistence.entity.User;
import com.spotroute.repository.BookingPaymentRepository;
import com.spotroute.repository.BookingRepository;
import com.spotroute.repository.RideRepository;
import com.spotroute.repository.StopRepository;
import com.spotroute.repository.UserRepository;
import com.spotroute.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class BookingService {

    private static final String CURRENCY = "NGN";

    private final BookingRepository bookingRepository;
    private final BookingPaymentRepository paymentRepository;
    private final RideRepository rideRepository;
    private final UserRepository userRepository;
    private final StopRepository stopRepository;

    @Transactional
    public BookingResponse createBooking(CreateBookingRequest request) {
        User user = currentUser();
        Ride ride = rideRepository.findByIdForUpdate(request.getRideId())
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found"));

        if (request.getRouteId() != null && !request.getRouteId().equals(ride.getRoute().getId())) {
            throw new BadRequestException("Ride does not belong to the requested route");
        }
        if (ride.getStatus() != RideStatus.SCHEDULED || !ride.getDepartureTime().isAfter(LocalDateTime.now())) {
            throw new BadRequestException("Ride is no longer available for booking");
        }
        if (ride.availableSeats() < request.getSeatCount()) {
            throw new BadRequestException("Not enough seats available. Only " + ride.availableSeats() + " left.");
        }

        Stop pickup = stopRepository.findById(request.getPickupStopId())
                .orElseThrow(() -> new ResourceNotFoundException("Pickup stop not found"));
        Stop dropoff = stopRepository.findById(request.getDestinationStopId())
                .orElseThrow(() -> new ResourceNotFoundException("Drop-off stop not found"));
        if (!pickup.getRoute().getId().equals(ride.getRoute().getId())
                || !dropoff.getRoute().getId().equals(ride.getRoute().getId())) {
            throw new BadRequestException("Stops must belong to this ride's route");
        }
        if (pickup.getSequenceOrder() == null || dropoff.getSequenceOrder() == null
                || pickup.getSequenceOrder() >= dropoff.getSequenceOrder()) {
            throw new BadRequestException("Pickup must come before drop-off on the route");
        }

        ride.setBookedSeats(ride.getBookedSeats() + request.getSeatCount());
        rideRepository.save(ride);
        BigDecimal total = ride.getRoute().getPricePerSeat().multiply(BigDecimal.valueOf(request.getSeatCount()));
        Booking booking = bookingRepository.save(Booking.builder()
                .user(user)
                .ride(ride)
                .pickupStop(pickup)
                .destinationStop(dropoff)
                .seatCount(request.getSeatCount())
                .totalAmount(total)
                .status(BookingStatus.PENDING)
                .build());
        return toResponse(booking);
    }

    @Transactional(readOnly = true)
    public PagedBookingsResponse getUserBookings(String status, int page, int limit) {
        User user = currentUser();
        if (page < 1 || limit < 1 || limit > 100) {
            throw new BadRequestException("Page must be at least 1 and limit must be between 1 and 100");
        }
        Pageable pageable = PageRequest.of(page - 1, limit, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Booking> result;
        if (status == null || status.isBlank()) {
            result = bookingRepository.findByUserIdOrderByCreatedAtDesc(user.getId(), pageable);
        } else if ("upcoming".equalsIgnoreCase(status)) {
            result = bookingRepository.findUpcomingByUserId(
                    user.getId(),
                    BookingStatus.PENDING,
                    BookingStatus.CONFIRMED,
                    LocalDateTime.now(),
                    pageable);
        } else {
            BookingStatus bookingStatus;
            try {
                bookingStatus = BookingStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("Status must be upcoming, pending, confirmed, or cancelled");
            }
            result = bookingRepository.findByUserIdAndStatusOrderByCreatedAtDesc(
                    user.getId(), bookingStatus, pageable);
        }
        return new PagedBookingsResponse(
                result.getContent().stream().map(this::toResponse).toList(),
                page,
                limit,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public BookingResponse getBooking(String bookingId) {
        User user = currentUser();
        Booking booking = bookingRepository.findByIdAndUserId(bookingId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        return toResponse(booking);
    }

    @Transactional
    public BookingCancellationResponse cancelBooking(String bookingId, CancelBookingRequest request) {
        User user = currentUser();
        Booking booking = bookingRepository.findByIdAndUserIdForUpdate(bookingId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        BookingPayment payment = paymentRepository.findByBookingIdForUpdate(bookingId).orElse(null);
        if (booking.getStatus() != BookingStatus.PENDING
                || (payment != null && payment.getStatus() != BookingPaymentStatus.FAILED)) {
            throw new BadRequestException("Only unpaid bookings can be cancelled");
        }

        Ride ride = rideRepository.findByIdForUpdate(booking.getRide().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found"));
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelledAt(LocalDateTime.now());
        booking.setCancellationReason(request.getReason());
        ride.setBookedSeats(Math.max(0, ride.getBookedSeats() - booking.getSeatCount()));
        bookingRepository.save(booking);
        rideRepository.save(ride);
        return new BookingCancellationResponse(
                booking.getId(),
                "cancelled",
                booking.getCancelledAt(),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                CURRENCY);
    }

    private BookingResponse toResponse(Booking booking) {
        Optional<BookingPayment> payment = paymentRepository.findByBookingId(booking.getId());
        return BookingResponse.from(booking, payment.orElse(null));
    }

    private User currentUser() {
        User principal = SecurityUtil.getLoggedInUserFromContext();
        if (principal == null) {
            throw new ResourceNotFoundException("User not found");
        }
        return userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
