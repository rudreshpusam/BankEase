package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.BankSummaryReportDTO;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.SortedSet;

/**
 * Adds up the totals for a set of branches and keeps them cached. It checks no permission, because a
 * cached answer would skip the check: go through {@link ReportService}.
 */
@Service
@RequiredArgsConstructor
class BankSummaryService {

    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final LoanRepository loanRepository;
    private final FixedDepositRepository fdRepository;
    private final SipPlanRepository sipRepository;
    private final SwpPlanRepository swpRepository;
    private final InsurancePolicyRepository policyRepository;
    private final InsuranceClaimRepository claimRepository;

    /** The branches are part of the cache key, so one branch never gets another branch's totals. */
    @Cacheable(value = "bankSummary", key = "#branchIds.toString()")
    public BankSummaryReportDTO summarize(SortedSet<Long> branchIds) {
        BigDecimal totalBalance = accountRepository.sumBalanceInBranches(branchIds);
        return new BankSummaryReportDTO(
                customerRepository.countByHomeBranchIdIn(branchIds),
                userRepository.countByRoleAndBranchIdIn(Role.EMPLOYEE, branchIds),
                // Applications that are waiting or were turned down aren't accounts yet.
                accountRepository.countByStatusNotInAndCustomerHomeBranchIdIn(
                        List.of(AccountStatus.PENDING, AccountStatus.REJECTED), branchIds),
                totalBalance != null ? totalBalance : BigDecimal.ZERO,
                transactionRepository.countInBranches(branchIds),
                loanRepository.countByStatusAndCustomerHomeBranchIdIn(LoanStatus.PENDING, branchIds),
                loanRepository.countByStatusAndCustomerHomeBranchIdIn(LoanStatus.APPROVED, branchIds),
                fdRepository.countByStatusAndCustomerHomeBranchIdIn(FdStatus.ACTIVE, branchIds),
                sipRepository.countByStatusAndCustomerHomeBranchIdIn(PlanStatus.ACTIVE, branchIds),
                swpRepository.countByStatusAndCustomerHomeBranchIdIn(PlanStatus.ACTIVE, branchIds),
                policyRepository.countByStatusAndCustomerHomeBranchIdIn(PolicyStatus.ACTIVE, branchIds),
                claimRepository.countByStatusAndPolicyCustomerHomeBranchIdIn(ClaimStatus.SUBMITTED, branchIds)
        );
    }
}
