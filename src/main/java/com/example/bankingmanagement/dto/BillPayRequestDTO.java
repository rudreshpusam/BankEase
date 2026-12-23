package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.BillerCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class BillPayRequestDTO {

    @NotBlank(message = "Account number is required")
    private String accountNumber;

    @NotNull(message = "Biller category is required")
    private BillerCategory category;

    @NotBlank(message = "Biller name is required")
    private String billerName;

    @NotBlank(message = "Consumer / mobile number is required")
    private String consumerNumber;

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "1.00", message = "Minimum bill payment is 1.00")
    private BigDecimal amount;

    /** One-time code, needed when today's payments reach ₹50,000. */
    private String otpCode;
}
