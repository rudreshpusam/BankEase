package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.SwpFrequency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class SwpRequestDTO {

    @NotBlank(message = "Linked account number is required")
    private String linkedAccountNumber;

    @NotBlank(message = "Fund name is required")
    private String fundName;

    @NotNull(message = "Initial corpus is required")
    @DecimalMin(value = "5000.00", message = "Minimum SWP corpus is 5000.00")
    private BigDecimal initialCorpus;

    @NotNull(message = "Withdrawal amount is required")
    @DecimalMin(value = "100.00", message = "Minimum withdrawal amount is 100.00")
    private BigDecimal withdrawalAmount;

    @NotNull(message = "Frequency is required")
    private SwpFrequency frequency;
}
