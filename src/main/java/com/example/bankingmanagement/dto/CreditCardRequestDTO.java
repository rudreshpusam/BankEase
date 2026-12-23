package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class CreditCardRequestDTO {

    @NotBlank(message = "Linked account number is required")
    private String linkedAccountNumber;

    @NotNull(message = "Credit limit is required")
    @DecimalMin(value = "10000.00", message = "Minimum credit limit is 10,000.00")
    @jakarta.validation.constraints.DecimalMax(value = "200000.00", message = "You can ask for a credit limit of up to ₹2,00,000. The bank can raise it later.")
    private BigDecimal creditLimit = new BigDecimal("100000.00");
}
