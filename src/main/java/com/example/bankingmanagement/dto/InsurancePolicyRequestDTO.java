package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.InsuranceType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class InsurancePolicyRequestDTO {

    @NotBlank(message = "Linked account number is required")
    private String linkedAccountNumber;

    @NotNull(message = "Insurance type is required")
    private InsuranceType insuranceType;

    @NotNull(message = "Coverage amount is required")
    @DecimalMin(value = "10000.00", message = "Minimum coverage is 10000.00")
    private BigDecimal coverageAmount;

    @NotNull(message = "Tenure in years is required")
    @Min(value = 1, message = "Minimum tenure is 1 year")
    @Max(value = 40, message = "Maximum tenure is 40 years")
    private Integer tenureYears;
}
