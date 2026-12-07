package com.spotroute.controller;

import com.spotroute.dto.request.AddEmergencyContactRequest;
import com.spotroute.dto.request.FundWalletRequest;
import com.spotroute.dto.request.UpdateRiderProfileRequest;
import com.spotroute.dto.request.VerifyWalletFundingRequest;
import com.spotroute.dto.response.ApiResponse;
import com.spotroute.dto.response.EmergencyContactResponse;
import com.spotroute.dto.response.PaymentResponse;
import com.spotroute.dto.response.RiderProfileResponse;
import com.spotroute.dto.response.UserAccountResponse;
import com.spotroute.persistence.entity.User;
import com.spotroute.service.UserAccountService;
import com.spotroute.service.UserWalletService;
import com.spotroute.util.SecurityUtil;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/v1/users/me")
@RequiredArgsConstructor
public class UserAccountController {

    private final UserAccountService accountService;
    private final UserWalletService walletService;

    @GetMapping
    @Operation(summary = "Get current user's account profile")
    public ResponseEntity<ApiResponse<UserAccountResponse>> getMyAccount() {
        User user = SecurityUtil.getLoggedInUserFromContext();
        return ResponseEntity.ok(ApiResponse.ok(accountService.getAccount(user)));
    }

    @PatchMapping
    @Operation(summary = "Update the current user's rider profile")
    public ResponseEntity<ApiResponse<RiderProfileResponse>> updateMyProfile(
            @Valid @RequestBody UpdateRiderProfileRequest request) {
        User user = SecurityUtil.getLoggedInUserFromContext();
        return ResponseEntity.ok(ApiResponse.ok(
                "Profile updated",
                accountService.updateProfile(user, request)));
    }

    @PostMapping("/emergency-contact")
    @Operation(summary = "Add or update the current user's emergency contact")
    public ResponseEntity<ApiResponse<EmergencyContactResponse>> saveEmergencyContact(
            @Valid @RequestBody AddEmergencyContactRequest request) {
        User user = SecurityUtil.getLoggedInUserFromContext();
        EmergencyContactResponse contact = accountService.saveEmergencyContact(user, request);
        return ResponseEntity.ok(ApiResponse.ok("Emergency contact saved", contact));
    }

    @PostMapping("/wallet/fund")
    @Operation(summary = "Initialize a wallet funding payment")
    public ResponseEntity<ApiResponse<PaymentResponse>> fundWallet(
            @Valid @RequestBody FundWalletRequest request) {
        User user = SecurityUtil.getLoggedInUserFromContext();
        PaymentResponse payment = walletService.initializeFunding(user, request);
        return ResponseEntity.ok(ApiResponse.ok("Wallet funding initialized", payment));
    }

    @PostMapping("/wallet/verify")
    @Operation(summary = "Verify a wallet funding payment")
    public ResponseEntity<ApiResponse<PaymentResponse>> verifyWalletFunding(
            @Valid @RequestBody VerifyWalletFundingRequest request) {
        User user = SecurityUtil.getLoggedInUserFromContext();
        PaymentResponse payment = walletService.verifyFunding(
                user, request.getTransactionId(), request.getPaymentReference());
        return ResponseEntity.ok(ApiResponse.ok(payment));
    }
}
