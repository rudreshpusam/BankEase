package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.PlanStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class PlanStatusUpdateDTO {

    @NotNull(message = "Status is required")
    private PlanStatus status;
}
