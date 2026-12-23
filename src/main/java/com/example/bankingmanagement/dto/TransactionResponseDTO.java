package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.TransactionStatus;
import com.example.bankingmanagement.model.TransactionType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransactionResponseDTO {
    private Long id;
    private String referenceNumber;
    private TransactionType type;
    private BigDecimal amount;
    private BigDecimal balanceAfter;
    private String description;
    private String sourceAccountNumber;
    private String targetAccountNumber;
    private TransactionStatus status;
    private LocalDateTime createdAt;
}
