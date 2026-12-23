package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.FdStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RdResponseDTO {
    private Long id;
    private String rdNumber;
    private String customerName;
    private String linkedAccountNumber;
    private BigDecimal monthlyInstallment;
    private Integer tenureMonths;
    private Integer installmentsPaid;
    private BigDecimal totalDeposited;
    private BigDecimal interestRate;
    private BigDecimal maturityAmount;
    private FdStatus status;
    private LocalDate nextInstallmentDate;
    private LocalDate maturityDate;
    private LocalDateTime createdAt;
}
