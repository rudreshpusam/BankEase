package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RateReviewDTO {

    @NotNull(message = "Approve or reject")
    private Boolean approve;

    @Size(max = 255)
    private String remarks;
}
