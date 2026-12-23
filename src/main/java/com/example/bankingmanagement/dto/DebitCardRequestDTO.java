package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class DebitCardRequestDTO {

    @NotBlank(message = "Linked account number is required")
    private String linkedAccountNumber;

    @NotNull(message = "Daily limit is required")
    @DecimalMin(value = "1000.00", message = "Minimum daily limit is 1000.00")
    private BigDecimal dailyLimit = new BigDecimal("50000.00");
}
