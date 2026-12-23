package com.example.bankingmanagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BankSummaryReportDTO implements Serializable {
    private long totalCustomers;
    private long totalEmployees;
    private long totalAccounts;
    private BigDecimal totalBankBalance;
    private long totalTransactions;
    private long pendingLoans;
    private long activeLoans;
    private long activeFixedDeposits;
    private long activeSips;
    private long activeSwps;
    private long activeInsurancePolicies;
    private long submittedInsuranceClaims;
}
