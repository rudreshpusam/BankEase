package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class DebitCardLimitDTO {

    @NotNull(message = "Daily limit is required")
    @DecimalMin(value = "1000.00", message = "Minimum daily limit is 1000.00")
    private BigDecimal dailyLimit;
}
