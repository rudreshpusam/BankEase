package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.TransferRail;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ExternalTransferRequestDTO {

    @NotBlank(message = "Source account number is required")
    private String sourceAccountNumber;

    @NotBlank(message = "Beneficiary name is required")
    private String beneficiaryName;

    @NotBlank(message = "Destination account number is required")
    private String destinationAccountNumber;

    @NotBlank(message = "Destination bank name is required")
    private String destinationBankName;

    @NotBlank(message = "IFSC or SWIFT BIC code is required")
    private String routingCode;

    @NotNull(message = "Transfer rail is required")
    private TransferRail rail;

    private String currency = "INR";

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "1.00", message = "Amount must be at least 1.00")
    private BigDecimal amount;

    private String remarks;

    /** One-time code, needed for payments of ₹50,000 or more (or when today's payments reach that). */
    private String otpCode;
}
