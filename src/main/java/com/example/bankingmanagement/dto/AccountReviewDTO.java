package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AccountReviewDTO {

    @NotNull(message = "approve flag is required")
    private Boolean approve;

    /** Required when rejecting: the customer sees it as the reason. */
    @Size(max = 200, message = "Keep the note under 200 characters")
    private String remarks;
}
