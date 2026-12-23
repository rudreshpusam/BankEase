package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class InsuranceClaimRequestDTO {

    @NotNull(message = "Claim amount is required")
    @DecimalMin(value = "100.00", message = "Minimum claim amount is 100.00")
    private BigDecimal claimAmount;

    @NotBlank(message = "Claim reason is required")
    private String reason;
}
