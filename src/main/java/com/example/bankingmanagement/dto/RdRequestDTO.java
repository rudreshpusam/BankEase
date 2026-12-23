package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class RdRequestDTO {

    @NotBlank(message = "Linked account number is required")
    private String linkedAccountNumber;

    @NotNull(message = "Monthly installment is required")
    @DecimalMin(value = "500.00", message = "Minimum RD installment is 500.00")
    private BigDecimal monthlyInstallment;

    @NotNull(message = "Tenure in months is required")
    @Min(value = 6, message = "Minimum RD tenure is 6 months")
    @Max(value = 120, message = "Maximum RD tenure is 120 months")
    private Integer tenureMonths;
}
