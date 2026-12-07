package com.spotroute.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.spotroute.core.enums.BookingPaymentMethod;
import com.spotroute.core.enums.BookingPaymentStatus;
import com.spotroute.core.enums.BookingStatus;
import com.spotroute.core.enums.RideStatus;
import com.spotroute.core.exceptions.CustomException;
import com.spotroute.dto.request.BookingPaymentRequest;
import com.spotroute.dto.request.VerifyBookingPaymentRequest;
import com.spotroute.dto.response.BookingPaymentDetailsResponse;
import com.spotroute.dto.response.BookingPaymentResponse;
import com.spotroute.exception.BadRequestException;
import com.spotroute.exception.ResourceNotFoundException;
import com.spotroute.persistence.entity.Booking;
import com.spotroute.persistence.entity.BookingPayment;
import com.spotroute.persistence.entity.User;
import com.spotroute.persistence.entity.UserWallet;
import com.spotroute.persistence.entity.UserWalletTransaction;
import com.spotroute.persistence.entity.WalletTransaction.TransactionStatus;
import com.spotroute.persistence.entity.WalletTransaction.TransactionType;
import com.spotroute.repository.BookingPaymentRepository;
import com.spotroute.repository.BookingRepository;
import com.spotroute.repository.UserRepository;
import com.spotroute.repository.UserWalletRepository;
import com.spotroute.repository.UserWalletTransactionRepository;
import com.spotroute.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookingPaymentService {

    private static final String CURRENCY = "NGN";

    private final BookingRepository bookingRepository;
    private final BookingPaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final UserWalletRepository walletRepository;
    private final UserWalletTransactionRepository walletTransactionRepository;
    private final WebClient.Builder webClientBuilder;

    @Value("${flutterwave.secret-key:}")
    private String flutterwaveSecretKey;

    @Value("${flutterwave.base-url:https://api.flutterwave.com/v3}")
    private String flutterwaveBaseUrl;

    @Transactional
    public BookingPaymentResponse pay(String bookingId, BookingPaymentRequest request) {
        User user = currentUser();
        Booking booking = ownedBookingForUpdate(bookingId, user);
        BookingPayment existing = paymentRepository.findByBookingIdForUpdate(bookingId).orElse(null);

        if (existing != null && isFinal(existing.getStatus())) {
            if (existing.getMethod() == request.getPaymentMethod()) {
                return paymentResponse(booking, existing, currentWalletBalance(user));
            }
            throw new BadRequestException("Booking already has a completed payment");
        }
        ensurePayable(booking);
        if (existing != null && existing.getStatus() == BookingPaymentStatus.PENDING) {
            if (existing.getMethod() == BookingPaymentMethod.TRANSFER
                    && request.getPaymentMethod() == BookingPaymentMethod.TRANSFER) {
                return paymentResponse(booking, existing, null);
            }
            throw new BadRequestException("A payment is already in progress");
        }

        return switch (request.getPaymentMethod()) {
            case WALLET -> payByWallet(booking, user, existing);
            case CASH -> payByCash(booking, existing);
            case TRANSFER -> startTransfer(booking, user, request, existing);
        };
    }

    @Transactional
    public BookingPaymentResponse verifyTransfer(String bookingId, VerifyBookingPaymentRequest request) {
        User user = currentUser();
        Booking booking = ownedBookingForUpdate(bookingId, user);
        BookingPayment payment = paymentRepository.findByBookingIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking payment not found"));
        if (payment.getMethod() != BookingPaymentMethod.TRANSFER
                || !request.getPaymentReference().equals(payment.getReference())) {
            throw new BadRequestException("Payment reference does not match this booking");
        }
        if (payment.getStatus() == BookingPaymentStatus.PAID) {
            return paymentResponse(booking, payment, null);
        }
        if (payment.getStatus() != BookingPaymentStatus.PENDING) {
            throw new BadRequestException("Booking payment is not pending");
        }
        requireGatewayConfiguration();

        JsonNode gatewayResponse;
        try {
            gatewayResponse = webClientBuilder.baseUrl(flutterwaveBaseUrl).build()
                    .get()
                    .uri("/transactions/{transactionId}/verify", request.getTransactionId())
                    .headers(headers -> headers.setBearerAuth(flutterwaveSecretKey))
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block();
        } catch (WebClientResponseException | WebClientRequestException ex) {
            log.warn("Could not verify booking payment with Flutterwave: {}", ex.getMessage());
            throw new CustomException("Could not verify booking payment with the payment provider",
                    HttpStatus.BAD_GATEWAY);
        }

        JsonNode data = gatewayResponse == null ? null : gatewayResponse.path("data");
        if (gatewayResponse == null || !"success".equals(gatewayResponse.path("status").asText())
                || data == null || data.isMissingNode()
                || !request.getTransactionId().equals(data.path("id").asText())
                || !payment.getReference().equals(data.path("tx_ref").asText())
                || !CURRENCY.equals(data.path("currency").asText())
                || !data.path("amount").isNumber()
                || data.path("amount").decimalValue().compareTo(payment.getAmount()) != 0) {
            throw new BadRequestException("Payment details do not match this booking");
        }
        if (!"successful".equals(data.path("status").asText())) {
            payment.setStatus(BookingPaymentStatus.FAILED);
            payment.setTransactionId(request.getTransactionId());
            paymentRepository.save(payment);
            return paymentResponse(booking, payment, null);
        }

        payment.setStatus(BookingPaymentStatus.PAID);
        payment.setTransactionId(request.getTransactionId());
        payment.setPaidAt(LocalDateTime.now());
        booking.setStatus(BookingStatus.CONFIRMED);
        paymentRepository.save(payment);
        bookingRepository.save(booking);
        return paymentResponse(booking, payment, null);
    }

    private BookingPaymentResponse payByWallet(Booking booking, User user, BookingPayment existing) {
        User lockedUser = userRepository.findByIdForUpdate(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        UserWallet wallet = walletRepository.findByUserIdForUpdate(lockedUser.getId())
                .orElseGet(() -> walletRepository.save(UserWallet.builder()
                        .user(lockedUser).balance(BigDecimal.ZERO).build()));
        if (wallet.getBalance().compareTo(booking.getTotalAmount()) < 0) {
            throw new BadRequestException("Insufficient wallet balance");
        }

        String reference = newReference("BKG");
        wallet.setBalance(wallet.getBalance().subtract(booking.getTotalAmount()));
        walletRepository.save(wallet);

        BookingPayment payment = paymentFor(booking, existing, BookingPaymentMethod.WALLET);
        payment.setStatus(BookingPaymentStatus.PAID);
        payment.setReference(reference);
        payment.setPaidAt(LocalDateTime.now());
        paymentRepository.save(payment);
        booking.setStatus(BookingStatus.CONFIRMED);
        bookingRepository.save(booking);

        walletTransactionRepository.save(UserWalletTransaction.builder()
                .wallet(wallet)
                .amount(booking.getTotalAmount())
                .description("Booking payment " + booking.getId())
                .reference(reference)
                .type(TransactionType.DEBIT)
                .status(TransactionStatus.COMPLETED)
                .build());
        return paymentResponse(booking, payment, wallet.getBalance());
    }

    private BookingPaymentResponse payByCash(Booking booking, BookingPayment existing) {
        BookingPayment payment = paymentFor(booking, existing, BookingPaymentMethod.CASH);
        payment.setStatus(BookingPaymentStatus.PAY_ON_RIDE);
        payment.setReference(newReference("CASH"));
        paymentRepository.save(payment);
        booking.setStatus(BookingStatus.CONFIRMED);
        bookingRepository.save(booking);
        return paymentResponse(booking, payment, null);
    }

    private BookingPaymentResponse startTransfer(
            Booking booking,
            User user,
            BookingPaymentRequest request,
            BookingPayment existing) {
        requireGatewayConfiguration();
        String reference = newReference("BKG");
        BookingPayment payment = paymentFor(booking, existing, BookingPaymentMethod.TRANSFER);
        payment.setReference(reference);
        payment.setStatus(BookingPaymentStatus.PENDING);
        paymentRepository.save(payment);

        Map<String, Object> payload = Map.of(
                "tx_ref", reference,
                "amount", booking.getTotalAmount(),
                "currency", CURRENCY,
                "redirect_url", request.getRedirectUrl() == null || request.getRedirectUrl().isBlank()
                        ? "http://localhost:5000/payment/callback"
                        : request.getRedirectUrl(),
                "payment_options", "card,banktransfer",
                "customer", Map.of(
                        "email", user.getEmail(),
                        "phonenumber", user.getPhone(),
                        "name", user.getFirstName() + " " + user.getLastName()),
                "meta", Map.of("bookingId", booking.getId()),
                "customizations", Map.of(
                        "title", "SpotRoute Booking",
                        "description", "Payment for booking " + booking.getId()));

        JsonNode gatewayResponse;
        try {
            gatewayResponse = webClientBuilder.baseUrl(flutterwaveBaseUrl).build()
                    .post()
                    .uri("/payments")
                    .headers(headers -> headers.setBearerAuth(flutterwaveSecretKey))
                    .bodyValue(payload)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block();
        } catch (WebClientResponseException | WebClientRequestException ex) {
            log.warn("Could not initialize booking payment with Flutterwave: {}", ex.getMessage());
            throw new CustomException("Could not initialize booking payment with the payment provider",
                    HttpStatus.BAD_GATEWAY);
        }
        String paymentLink = gatewayResponse == null ? "" : gatewayResponse.path("data").path("link").asText("");
        if (gatewayResponse == null || !"success".equals(gatewayResponse.path("status").asText())
                || paymentLink.isBlank()) {
            throw new CustomException("Payment provider did not return a booking payment link",
                    HttpStatus.BAD_GATEWAY);
        }

        payment.setPaymentLink(paymentLink);
        paymentRepository.save(payment);
        return paymentResponse(booking, payment, null);
    }

    private BookingPayment paymentFor(
            Booking booking,
            BookingPayment existing,
            BookingPaymentMethod method) {
        BookingPayment payment = existing == null ? new BookingPayment() : existing;
        payment.setBooking(booking);
        payment.setMethod(method);
        payment.setAmount(booking.getTotalAmount());
        payment.setCurrency(CURRENCY);
        return payment;
    }

    private boolean isFinal(BookingPaymentStatus status) {
        return status == BookingPaymentStatus.PAID || status == BookingPaymentStatus.PAY_ON_RIDE;
    }

    private void ensurePayable(Booking booking) {
        if (booking.getStatus() != BookingStatus.PENDING
                || booking.getRide().getStatus() != RideStatus.SCHEDULED
                || !booking.getRide().getDepartureTime().isAfter(LocalDateTime.now())) {
            throw new BadRequestException("Booking is not payable");
        }
    }

    private Booking ownedBookingForUpdate(String bookingId, User user) {
        return bookingRepository.findByIdAndUserIdForUpdate(bookingId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
    }

    private BookingPaymentResponse paymentResponse(Booking booking, BookingPayment payment, BigDecimal balance) {
        return new BookingPaymentResponse(
                booking.getId(),
                booking.getStatus() == BookingStatus.PENDING
                        ? "pending_payment"
                        : booking.getStatus().name().toLowerCase(Locale.ROOT),
                BookingPaymentDetailsResponse.from(payment),
                balance);
    }

    private BigDecimal currentWalletBalance(User user) {
        return walletRepository.findByUserIdForUpdate(user.getId())
                .map(UserWallet::getBalance)
                .orElse(null);
    }

    private User currentUser() {
        User principal = SecurityUtil.getLoggedInUserFromContext();
        if (principal == null) {
            throw new ResourceNotFoundException("User not found");
        }
        return userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private String newReference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
    }

    private void requireGatewayConfiguration() {
        if (flutterwaveSecretKey == null || flutterwaveSecretKey.isBlank()) {
            throw new CustomException("Booking transfer payment is not configured", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }
}
