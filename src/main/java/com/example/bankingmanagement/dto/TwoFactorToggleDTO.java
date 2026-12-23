package com.example.bankingmanagement.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class TwoFactorToggleDTO {

    @NotNull(message = "enabled flag is required")
    private Boolean enabled;

    /** Needed when turning 2FA off. */
    private String currentPassword;
}
