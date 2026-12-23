package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class JointHolderRequestDTO {

    @NotNull(message = "Secondary customerId is required")
    private Long customerId;
}
