package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.AccountStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AccountStatusUpdateDTO {

    @NotNull(message = "Account status is required")
    private AccountStatus status;
}
