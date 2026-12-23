package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Data
public class NomineeRequestDTO {

    @NotBlank(message = "Asset type is required (ACCOUNT, FIXED_DEPOSIT, INSURANCE)")
    private String assetType;

    @NotBlank(message = "Asset reference number is required")
    private String assetReference;

    @NotBlank(message = "Nominee name is required")
    private String nomineeName;

    @NotBlank(message = "Relationship is required")
    private String relationship;

    private LocalDate dateOfBirth;

    @NotNull(message = "Share percentage is required")
    @Min(value = 1, message = "Minimum share is 1%")
    @Max(value = 100, message = "Maximum share is 100%")
    private Integer sharePercentage = 100;
}
