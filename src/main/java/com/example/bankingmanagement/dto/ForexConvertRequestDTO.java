package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ForexConvertRequestDTO {

    @NotBlank(message = "Linked INR account number is required")
    private String linkedInrAccountNumber;

    @NotBlank(message = "Foreign currency code is required (e.g. USD, EUR, GBP)")
    private String currency;

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "1.00", message = "Minimum conversion amount is 1.00")
    private BigDecimal amount;
}
