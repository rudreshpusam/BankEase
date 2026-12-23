package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class CreditCardSpendDTO {

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "1.00", message = "Minimum spend amount is 1.00")
    private BigDecimal amount;

    @NotBlank(message = "Merchant name is required")
    private String merchant;
}
