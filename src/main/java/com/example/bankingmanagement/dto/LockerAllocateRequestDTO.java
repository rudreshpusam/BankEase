package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.LockerSize;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class LockerAllocateRequestDTO {
    @NotBlank(message = "Linked account number is required")
    private String linkedAccountNumber;

    @NotNull(message = "Locker size is required")
    private LockerSize size;
}
