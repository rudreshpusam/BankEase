package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class UpiRegisterRequestDTO {

    @NotBlank(message = "Account number is required")
    private String accountNumber;

    @NotBlank(message = "UPI handle is required")
    @Pattern(regexp = "^[a-zA-Z0-9._-]{3,30}$", message = "UPI handle must be 3-30 alphanumeric characters")
    private String handle;
}
