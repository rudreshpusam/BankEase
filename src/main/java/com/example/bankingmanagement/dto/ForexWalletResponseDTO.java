package com.example.bankingmanagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ForexWalletResponseDTO {
    private Long id;
    private String walletNumber;
    private String customerName;
    private String linkedInrAccountNumber;
    private String currency;
    private BigDecimal balance;
    private LocalDateTime updatedAt;
}
