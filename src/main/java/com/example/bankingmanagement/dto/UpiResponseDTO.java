package com.example.bankingmanagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpiResponseDTO {
    private Long id;
    private String vpa;
    private String accountNumber;
    private String customerName;
    private String qrPayload;
    private boolean active;
    private LocalDateTime createdAt;
}
