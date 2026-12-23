package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.*;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.InsuranceClaimRepository;
import com.example.bankingmanagement.repository.InsurancePolicyRepository;
import com.example.bankingmanagement.repository.TransactionRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InsuranceService {

    private final InsurancePolicyRepository policyRepository;
    private final InsuranceClaimRepository claimRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;

    @Transactional
    public InsurancePolicyResponseDTO buyPolicy(InsurancePolicyRequestDTO dto) {
        Account account = accountRepository.findByAccountNumberForUpdate(dto.getLinkedAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getLinkedAccountNumber()));

        currentUserService.assertCustomerAccess(account.getCustomer().getId(), Permission.MANAGE_INSURANCE);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE to purchase insurance.");
        }

        BigDecimal coverage = dto.getCoverageAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal premium = calculateAnnualPremium(dto.getInsuranceType(), coverage);

        if (account.getBalance().compareTo(premium) < 0) {
            throw new InsufficientBalanceException("Insufficient balance for first annual premium. Required: " + premium);
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().subtract(premium);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        String policyNumber = "POL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        LocalDate startDate = LocalDate.now();

        InsurancePolicy policy = new InsurancePolicy();
        policy.setPolicyNumber(policyNumber);
        policy.setCustomer(account.getCustomer());
        policy.setLinkedAccount(account);
        policy.setInsuranceType(dto.getInsuranceType());
        policy.setCoverageAmount(coverage);
        policy.setPremiumAmount(premium);
        policy.setTenureYears(dto.getTenureYears());
        policy.setStatus(PolicyStatus.ACTIVE);
        policy.setStartDate(startDate);
        policy.setNextPremiumDate(startDate.plusYears(1));
        policy.setEndDate(startDate.plusYears(dto.getTenureYears()));
        policy.setCreatedAt(now);

        InsurancePolicy savedPolicy = policyRepository.save(policy);

        recordTx(TransactionType.WITHDRAWAL, premium, newBalance,
                "Insurance initial premium (" + policyNumber + ")", account, null, now);

        return toPolicyDTO(savedPolicy);
    }

    @Transactional
    public InsurancePolicyResponseDTO payPremium(String policyNumber) {
        InsurancePolicy policy = policyRepository.findByPolicyNumber(policyNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Insurance policy not found: " + policyNumber));

        currentUserService.assertCustomerAccess(policy.getCustomer().getId(), Permission.MANAGE_INSURANCE);
        if (policy.getStatus() != PolicyStatus.ACTIVE) {
            throw new InvalidAccountStateException("Policy is not ACTIVE.");
        }

        Account account = accountRepository.findByAccountNumberForUpdate(policy.getLinkedAccount().getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Linked account not found"));

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE.");
        }
        if (account.getBalance().compareTo(policy.getPremiumAmount()) < 0) {
            throw new InsufficientBalanceException("Insufficient balance for premium payment.");
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().subtract(policy.getPremiumAmount());
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        policy.setNextPremiumDate(policy.getNextPremiumDate().plusYears(1));
        InsurancePolicy savedPolicy = policyRepository.save(policy);

        recordTx(TransactionType.WITHDRAWAL, policy.getPremiumAmount(), newBalance,
                "Insurance renewal premium (" + policyNumber + ")", account, null, now);

        return toPolicyDTO(savedPolicy);
    }

    @Transactional
    public InsuranceClaimResponseDTO fileClaim(String policyNumber, InsuranceClaimRequestDTO dto) {
        InsurancePolicy policy = policyRepository.findByPolicyNumber(policyNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Insurance policy not found: " + policyNumber));

        currentUserService.assertCustomerAccess(policy.getCustomer().getId(), Permission.MANAGE_INSURANCE);
        if (policy.getStatus() != PolicyStatus.ACTIVE) {
            throw new InvalidAccountStateException("Claims can only be filed against ACTIVE policies.");
        }

        BigDecimal claimAmount = dto.getClaimAmount().setScale(2, RoundingMode.HALF_UP);
        if (claimAmount.compareTo(policy.getCoverageAmount()) > 0) {
            throw new IllegalArgumentException("Claim amount exceeds policy coverage limit of " + policy.getCoverageAmount());
        }
        // All claims on a policy together (waiting or paid) can't be more than its cover.
        BigDecimal alreadyClaimed = claimRepository.findByPolicyId(policy.getId()).stream()
                .map(c -> c.getStatus() == ClaimStatus.SUBMITTED ? c.getClaimAmount()
                        : c.getStatus() == ClaimStatus.APPROVED && c.getApprovedAmount() != null ? c.getApprovedAmount()
                        : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal remaining = policy.getCoverageAmount().subtract(alreadyClaimed);
        if (claimAmount.compareTo(remaining) > 0) {
            throw new IllegalArgumentException("Only " + remaining.max(BigDecimal.ZERO) + " of this policy's cover is left after earlier claims.");
        }

        InsuranceClaim claim = new InsuranceClaim();
        claim.setClaimNumber("CLM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        claim.setPolicy(policy);
        claim.setClaimAmount(claimAmount);
        claim.setReason(dto.getReason());
        claim.setStatus(ClaimStatus.SUBMITTED);
        claim.setCreatedAt(LocalDateTime.now());

        return toClaimDTO(claimRepository.save(claim));
    }

    @Transactional
    public InsuranceClaimResponseDTO reviewClaim(String claimNumber, InsuranceClaimReviewDTO dto) {
        currentUserService.assertPermission(Permission.MANAGE_INSURANCE);

        InsuranceClaim claim = claimRepository.findByClaimNumber(claimNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Insurance claim not found: " + claimNumber));
        currentUserService.assertCustomerAccess(claim.getPolicy().getCustomer().getId(), Permission.MANAGE_INSURANCE);

        if (claim.getStatus() != ClaimStatus.SUBMITTED) {
            throw new InvalidAccountStateException("Only SUBMITTED claims can be reviewed.");
        }

        LocalDateTime now = LocalDateTime.now();
        User reviewer = currentUserService.getCurrentUserOrNull();
        claim.setReviewedBy(reviewer != null ? reviewer.getEmail() : "SYSTEM");
        claim.setReviewedAt(now);

        if (!Boolean.TRUE.equals(dto.getApprove())) {
            claim.setApprovedAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            claim.setStatus(ClaimStatus.REJECTED);
            return toClaimDTO(claimRepository.save(claim));
        }

        BigDecimal payout = dto.getApprovedAmount() != null
                ? dto.getApprovedAmount().setScale(2, RoundingMode.HALF_UP)
                : claim.getClaimAmount();

        if (payout.compareTo(BigDecimal.ZERO) <= 0 || payout.compareTo(claim.getClaimAmount()) > 0) {
            throw new IllegalArgumentException("Approved amount must be between 0.01 and " + claim.getClaimAmount());
        }
        currentUserService.assertWithinApprovalLimit(CurrentUserService.ApprovalKind.CLAIM, payout);

        Account account = accountRepository.findByAccountNumberForUpdate(
                        claim.getPolicy().getLinkedAccount().getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Linked account not found"));

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE for claim payout.");
        }

        BigDecimal newBalance = account.getBalance().add(payout);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        recordTx(TransactionType.DEPOSIT, payout, newBalance,
                "Insurance claim settlement (" + claimNumber + ")", null, account, now);

        claim.setApprovedAmount(payout);
        claim.setStatus(ClaimStatus.APPROVED);
        return toClaimDTO(claimRepository.save(claim));
    }

    public PagedResponseDTO<InsurancePolicyResponseDTO> getPolicies(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        User user = currentUserService.getCurrentUserOrNull();

        Page<InsurancePolicyResponseDTO> policyPage;
        if (user == null || currentUserService.isStaff(user)) {
            policyPage = policyRepository.findByCustomerHomeBranchIdIn(currentUserService.branchesFor(Permission.MANAGE_INSURANCE), pageable).map(this::toPolicyDTO);
        } else {
            if (user.getCustomer() == null) {
                throw new ResourceNotFoundException("No customer profile linked to this user.");
            }
            policyPage = policyRepository.findByCustomerId(user.getCustomer().getId(), pageable).map(this::toPolicyDTO);
        }
        return PagedResponseDTO.from(policyPage);
    }

    public PagedResponseDTO<InsuranceClaimResponseDTO> getClaims(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        User user = currentUserService.getCurrentUserOrNull();

        Page<InsuranceClaimResponseDTO> claimPage;
        if (user == null || currentUserService.isStaff(user)) {
            claimPage = claimRepository.findByPolicyCustomerHomeBranchIdIn(currentUserService.branchesFor(Permission.MANAGE_INSURANCE), pageable).map(this::toClaimDTO);
        } else {
            if (user.getCustomer() == null) {
                throw new ResourceNotFoundException("No customer profile linked to this user.");
            }
            claimPage = claimRepository.findByCustomerId(user.getCustomer().getId(), pageable).map(this::toClaimDTO);
        }
        return PagedResponseDTO.from(claimPage);
    }

    private BigDecimal calculateAnnualPremium(InsuranceType type, BigDecimal coverage) {
        BigDecimal rate = switch (type) {
            case TERM -> new BigDecimal("0.008");
            case LIFE -> new BigDecimal("0.015");
            case HEALTH -> new BigDecimal("0.020");
            case VEHICLE -> new BigDecimal("0.025");
            case HOME -> new BigDecimal("0.010");
        };
        return coverage.multiply(rate).setScale(2, RoundingMode.HALF_UP);
    }

    private void recordTx(TransactionType type, BigDecimal amount, BigDecimal balanceAfter,
                          String desc, Account src, Account dst, LocalDateTime now) {
        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(type);
        tx.setAmount(amount);
        tx.setBalanceAfter(balanceAfter);
        tx.setDescription(desc);
        tx.setSourceAccount(src);
        tx.setTargetAccount(dst);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);
    }

    private InsurancePolicyResponseDTO toPolicyDTO(InsurancePolicy p) {
        return new InsurancePolicyResponseDTO(
                p.getId(),
                p.getPolicyNumber(),
                p.getCustomer().getId(),
                p.getCustomer().getFullName(),
                p.getLinkedAccount().getAccountNumber(),
                p.getInsuranceType(),
                p.getCoverageAmount(),
                p.getPremiumAmount(),
                p.getTenureYears(),
                p.getStatus(),
                p.getStartDate(),
                p.getNextPremiumDate(),
                p.getEndDate(),
                p.getCreatedAt()
        );
    }

    private InsuranceClaimResponseDTO toClaimDTO(InsuranceClaim c) {
        return new InsuranceClaimResponseDTO(
                c.getId(),
                c.getClaimNumber(),
                c.getPolicy().getPolicyNumber(),
                c.getPolicy().getCustomer().getFullName(),
                c.getClaimAmount(),
                c.getApprovedAmount(),
                c.getReason(),
                c.getStatus(),
                c.getReviewedBy(),
                c.getCreatedAt(),
                c.getReviewedAt()
        );
    }
}
