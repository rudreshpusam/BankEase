package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.AccountType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class AccountRequestDTO {

    private Long customerId;

    @NotNull(message = "Account type is required")
    private AccountType accountType;

    @DecimalMin(value = "0.00", message = "Initial deposit cannot be negative")
    @jakarta.validation.constraints.DecimalMax(value = "10000000.00", message = "Initial deposit can't be above ₹1,00,00,000")
    private BigDecimal initialDeposit = BigDecimal.ZERO;

    /**
     * Customers fund a new account by moving money from one of their existing accounts.
     * Staff with the cash permission can leave this empty to take a cash deposit at the counter.
     */
    private String fundingAccountNumber;
}
