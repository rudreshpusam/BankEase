package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.DisputeCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class SupportTicketRequestDTO {

    @NotNull(message = "Category is required")
    private DisputeCategory category;

    private String referenceNumber;
    private BigDecimal disputedAmount;

    @NotBlank(message = "Subject is required")
    private String subject;

    @NotBlank(message = "Description is required")
    private String description;
}
