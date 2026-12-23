package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.CardStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreditCardResponseDTO {
    private Long id;
    private String maskedCardNumber;
    private String cardHolderName;
    private String linkedAccountNumber;
    private BigDecimal creditLimit;
    private BigDecimal availableLimit;
    private BigDecimal outstandingBalance;
    private Long rewardPoints;
    private Integer billingDay;
    private LocalDate expiryDate;
    private CardStatus status;
    private LocalDateTime createdAt;
}
