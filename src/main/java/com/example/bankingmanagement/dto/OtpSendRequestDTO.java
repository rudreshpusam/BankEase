package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.OtpPurpose;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class OtpSendRequestDTO {

    @Email(message = "Enter a valid email")
    @NotBlank(message = "Email is required")
    private String email;

    @NotNull(message = "OTP purpose is required")
    private OtpPurpose purpose;

    private String channel = "EMAIL";
}
