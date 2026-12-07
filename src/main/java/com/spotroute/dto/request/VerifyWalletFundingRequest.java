package com.spotroute.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class VerifyWalletFundingRequest {

    @NotBlank(message = "Transaction ID is required")
    @Pattern(regexp = "^[0-9]+$", message = "Transaction ID must be numeric")
    private String transactionId;

    @NotBlank(message = "Payment reference is required")
    private String paymentReference;
}
