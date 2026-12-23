package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class UpiPayRequestDTO {

    @NotBlank(message = "Sender account number is required")
    private String fromAccountNumber;

    @NotBlank(message = "Receiver VPA is required")
    private String toVpa;

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "1.00", message = "Minimum UPI payment is 1.00")
    private BigDecimal amount;

    private String note;

    /** One-time code, needed for payments of ₹50,000 or more (or when today's payments reach that). */
    private String otpCode;
}
