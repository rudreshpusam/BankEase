package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.RateCode;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class RateProposalDTO {

    @NotNull(message = "Pick the rate to change")
    private RateCode rateCode;

    @NotNull(message = "Enter the new rate")
    @DecimalMin(value = "0.01", message = "The rate must be above 0%")
    @DecimalMax(value = "30.00", message = "The rate can't be above 30%")
    private BigDecimal annualRate;

    /** Leave empty to apply from the day it is approved. */
    private LocalDate effectiveFrom;

    @NotBlank(message = "Give a reason, e.g. RBI repo rate change")
    @Size(max = 255, message = "Keep the reason under 255 characters")
    private String reason;
}
