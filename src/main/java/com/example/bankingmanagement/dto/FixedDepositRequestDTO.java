package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class FixedDepositRequestDTO {

    @NotBlank(message = "Linked account number is required")
    private String linkedAccountNumber;

    @NotNull(message = "Principal amount is required")
    @DecimalMin(value = "1000.00", message = "Minimum FD amount is 1000.00")
    private BigDecimal principalAmount;

    @NotNull(message = "Tenure in months is required")
    @Min(value = 3, message = "Minimum FD tenure is 3 months")
    @Max(value = 120, message = "Maximum FD tenure is 120 months")
    private Integer tenureMonths;
}
