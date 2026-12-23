package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.PlanStatus;
import com.example.bankingmanagement.model.SwpFrequency;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SwpResponseDTO {
    private Long id;
    private String swpNumber;
    private Long customerId;
    private String customerName;
    private String linkedAccountNumber;
    private String fundName;
    private BigDecimal initialCorpus;
    private BigDecimal remainingCorpus;
    private BigDecimal withdrawalAmount;
    private SwpFrequency frequency;
    private Integer payoutsCompleted;
    private PlanStatus status;
    private LocalDate nextPayoutDate;
    private LocalDateTime createdAt;
}
