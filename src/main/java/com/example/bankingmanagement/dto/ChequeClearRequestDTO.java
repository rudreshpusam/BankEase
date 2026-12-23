package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ChequeClearRequestDTO {

    @NotBlank(message = "Cheque number is required")
    private String chequeNumber;

    @NotBlank(message = "Payee name is required")
    private String payeeName;

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "1.00", message = "Minimum cheque amount is 1.00")
    private BigDecimal amount;
}
