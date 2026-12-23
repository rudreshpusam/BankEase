package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.LoanStatus;
import com.example.bankingmanagement.model.LoanType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoanResponseDTO {
    private Long id;
    private String loanNumber;
    private Long customerId;
    private String customerName;
    private String linkedAccountNumber;
    private LoanType loanType;
    private BigDecimal principalAmount;
    private BigDecimal annualInterestRate;
    private Integer tenureMonths;
    private BigDecimal emiAmount;
    private BigDecimal remainingPrincipal;
    private Integer emisPaid;
    private LoanStatus status;
    private String purpose;
    private String approvedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
