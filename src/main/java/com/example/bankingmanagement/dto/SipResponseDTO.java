package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.PlanStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SipResponseDTO {
    private Long id;
    private String sipNumber;
    private Long customerId;
    private String customerName;
    private String linkedAccountNumber;
    private String fundName;
    private BigDecimal monthlyAmount;
    private Integer totalInstallments;
    private Integer installmentsPaid;
    private BigDecimal totalInvested;
    private BigDecimal estimatedValue;
    private BigDecimal expectedAnnualReturn;
    private PlanStatus status;
    private LocalDate nextInstallmentDate;
    private LocalDateTime createdAt;
}
