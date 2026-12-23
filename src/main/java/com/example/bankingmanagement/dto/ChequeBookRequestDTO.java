package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ChequeBookRequestDTO {

    @NotBlank(message = "Account number is required")
    private String accountNumber;

    @NotNull(message = "Total leaves is required")
    @Min(value = 5, message = "Minimum 5 leaves")
    @Max(value = 50, message = "Maximum 50 leaves")
    private Integer totalLeaves = 10;
}
