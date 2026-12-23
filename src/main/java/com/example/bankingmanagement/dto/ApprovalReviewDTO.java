package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ApprovalReviewDTO {
    @NotNull(message = "approve flag is required")
    private Boolean approve;
    private String remarks;
}
