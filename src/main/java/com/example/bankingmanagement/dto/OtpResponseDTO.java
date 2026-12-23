package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.OtpPurpose;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OtpResponseDTO {
    private String message;
    private OtpPurpose purpose;
    private String channel;
    private LocalDateTime expiresAt;
    private String demoOtp;
}
