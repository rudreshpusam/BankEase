package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class SipRequestDTO {

    @NotBlank(message = "Linked account number is required")
    private String linkedAccountNumber;

    @NotBlank(message = "Fund name is required")
    private String fundName;

    @NotNull(message = "Monthly amount is required")
    @DecimalMin(value = "100.00", message = "Minimum SIP amount is 100.00")
    private BigDecimal monthlyAmount;

    @NotNull(message = "Total installments is required")
    @Min(value = 3, message = "Minimum 3 installments")
    @Max(value = 360, message = "Maximum 360 installments")
    private Integer totalInstallments;
}
