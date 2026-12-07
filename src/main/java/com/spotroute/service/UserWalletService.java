package com.spotroute.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.spotroute.core.exceptions.CustomException;
import com.spotroute.dto.request.FundWalletRequest;
import com.spotroute.dto.response.PaymentResponse;
import com.spotroute.dto.response.WalletResponse;
import com.spotroute.exception.BadRequestException;
import com.spotroute.exception.ResourceNotFoundException;
import com.spotroute.persistence.entity.User;
import com.spotroute.persistence.entity.UserWallet;
import com.spotroute.persistence.entity.UserWalletTransaction;
import com.spotroute.persistence.entity.WalletTransaction;
import com.spotroute.repository.UserWalletRepository;
import com.spotroute.repository.UserWalletTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserWalletService {

    private static final String CURRENCY = "NGN";

    private final UserWalletRepository walletRepository;
    private final UserWalletTransactionRepository transactionRepository;
    private final WebClient.Builder webClientBuilder;

    @Value("${flutterwave.secret-key:}")
    private String flutterwaveSecretKey;

    @Value("${flutterwave.base-url:https://api.flutterwave.com/v3}")
    private String flutterwaveBaseUrl;

    @Transactional
    public WalletResponse getWallet(User user) {
        UserWallet wallet = getOrCreateWallet(user);
        List<WalletResponse.TransactionResponse> transactions =
                transactionRepository.findByWalletUserIdOrderByCreatedAtDesc(user.getId())
                        .stream()
                        .map(WalletResponse.TransactionResponse::from)
                        .toList();
        return WalletResponse.builder()
                .balance(wallet.getBalance())
                .transactions(transactions)
                .build();
    }

    @Transactional
    public PaymentResponse initializeFunding(User user, FundWalletRequest request) {
        requireGatewayConfiguration();
        UserWallet wallet = getOrCreateWallet(user);
        String reference = "WAL-" + UUID.randomUUID().toString().replace("-", "").toUpperCase();
        UserWalletTransaction transaction = transactionRepository.save(UserWalletTransaction.builder()
                .wallet(wallet)
                .amount(request.getAmount())
                .description("Wallet funding")
                .reference(reference)
                .type(WalletTransaction.TransactionType.CREDIT)
                .status(WalletTransaction.TransactionStatus.PENDING)
                .build());

        Map<String, Object> payload = Map.of(
                "tx_ref", reference,
                "amount", request.getAmount(),
                "currency", CURRENCY,
                "redirect_url", request.getRedirectUrl() == null || request.getRedirectUrl().isBlank()
                        ? "http://localhost:5000/payment/callback"
                        : request.getRedirectUrl(),
                "customer", Map.of(
                        "email", user.getEmail(),
                        "firstname", user.getFirstName(),
                        "lastname", user.getLastName(),
                        "phonenumber", user.getPhone()
                ),
                "meta", Map.of("walletTransactionId", transaction.getId()),
                "customizations", Map.of(
                        "title", "SpotRoute Wallet Funding",
                        "description", "Add funds to your SpotRoute wallet"
                )
        );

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
        } catch (WebClientResponseException | WebClientRequestException e) {
            throw new CustomException("Could not initialize wallet funding with the payment provider",
                    HttpStatus.BAD_GATEWAY);
        }

        String paymentLink = gatewayResponse == null ? "" : gatewayResponse.path("data").path("link").asText("");
        if (gatewayResponse == null || !"success".equals(gatewayResponse.path("status").asText())
                || paymentLink.isBlank()) {
            throw new CustomException("Payment provider did not return a funding link", HttpStatus.BAD_GATEWAY);
        }

        return PaymentResponse.builder()
                .paymentReference(reference)
                .paymentLink(paymentLink)
                .status("pending")
                .message("Complete payment, then verify the transaction to credit your wallet")
                .build();
    }

    @Transactional
    public PaymentResponse verifyFunding(User user, String transactionId, String paymentReference) {
        requireGatewayConfiguration();
        UserWalletTransaction transaction = transactionRepository
                .findByReferenceAndUserIdForUpdate(paymentReference, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Wallet funding transaction not found"));

        if (transaction.getStatus() == WalletTransaction.TransactionStatus.COMPLETED) {
            return fundingResponse(paymentReference, "success", "Wallet funding already verified");
        }
        if (transaction.getStatus() != WalletTransaction.TransactionStatus.PENDING) {
            throw new BadRequestException("Wallet funding transaction is not pending");
        }

        JsonNode gatewayResponse;
        try {
            gatewayResponse = webClientBuilder.baseUrl(flutterwaveBaseUrl).build()
                    .get()
                    .uri("/transactions/{transactionId}/verify", transactionId)
                    .headers(headers -> headers.setBearerAuth(flutterwaveSecretKey))
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block();
        } catch (WebClientResponseException | WebClientRequestException e) {
            throw new CustomException("Could not verify wallet funding with the payment provider",
                    HttpStatus.BAD_GATEWAY);
        }

        JsonNode data = gatewayResponse == null ? null : gatewayResponse.path("data");
        if (gatewayResponse == null || !"success".equals(gatewayResponse.path("status").asText())
                || data == null || data.isMissingNode()
                || !transactionId.equals(data.path("id").asText())
                || !paymentReference.equals(data.path("tx_ref").asText())
                || !CURRENCY.equals(data.path("currency").asText())
                || data.path("amount").decimalValue().compareTo(transaction.getAmount()) != 0) {
            throw new BadRequestException("Payment details do not match this wallet funding request");
        }

        if (!"successful".equals(data.path("status").asText())) {
            transaction.setStatus(WalletTransaction.TransactionStatus.FAILED);
            transactionRepository.save(transaction);
            return fundingResponse(paymentReference, "failed", "Wallet funding payment was not successful");
        }

        UserWallet wallet = walletRepository.findByUserIdForUpdate(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found"));
        wallet.setBalance(wallet.getBalance().add(transaction.getAmount()));
        walletRepository.save(wallet);
        transaction.setStatus(WalletTransaction.TransactionStatus.COMPLETED);
        transactionRepository.save(transaction);

        return fundingResponse(paymentReference, "success", "Wallet funded successfully");
    }

    private UserWallet getOrCreateWallet(User user) {
        return walletRepository.findByUserId(user.getId())
                .orElseGet(() -> walletRepository.save(UserWallet.builder()
                        .user(user)
                        .balance(BigDecimal.ZERO)
                        .build()));
    }

    private void requireGatewayConfiguration() {
        if (flutterwaveSecretKey == null || flutterwaveSecretKey.isBlank()) {
            throw new CustomException("Wallet funding is not configured", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private PaymentResponse fundingResponse(String reference, String status, String message) {
        return PaymentResponse.builder()
                .paymentReference(reference)
                .status(status)
                .message(message)
                .build();
    }
}
