package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CustomerBranchDTO {

    @NotNull(message = "Choose the customer's new branch")
    private Long branchId;
}
