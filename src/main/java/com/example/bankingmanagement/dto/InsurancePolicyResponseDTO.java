package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.InsuranceType;
import com.example.bankingmanagement.model.PolicyStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class InsurancePolicyResponseDTO {
    private Long id;
    private String policyNumber;
    private Long customerId;
    private String customerName;
    private String linkedAccountNumber;
    private InsuranceType insuranceType;
    private BigDecimal coverageAmount;
    private BigDecimal premiumAmount;
    private Integer tenureYears;
    private PolicyStatus status;
    private LocalDate startDate;
    private LocalDate nextPremiumDate;
    private LocalDate endDate;
    private LocalDateTime createdAt;
}
