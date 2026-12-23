package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class StandingInstructionRequestDTO {

    @NotBlank(message = "Source account number is required")
    private String sourceAccountNumber;

    @NotBlank(message = "Target account number is required")
    private String targetAccountNumber;

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "1.00", message = "Minimum standing transfer is 1.00")
    private BigDecimal amount;

    @NotBlank(message = "Frequency is required (DAILY, WEEKLY, MONTHLY)")
    private String frequency;

    private String description;

    /** One-time code, needed for payments of ₹50,000 or more (or when today's payments reach that). */
    private String otpCode;
}
