package com.example.bankingmanagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreditCardStatementDTO {
    private Long id;
    private String statementNumber;
    private LocalDate statementDate;
    private LocalDate dueDate;
    private BigDecimal totalDue;
    private BigDecimal minimumDue;
    private boolean lateFeeApplied;
    private boolean paid;
    private LocalDateTime paidAt;
}
