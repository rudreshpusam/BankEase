package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.LoanRequestDTO;
import com.example.bankingmanagement.dto.LoanResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.LoanRepository;
import com.example.bankingmanagement.repository.TransactionRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LoanService {

    private final LoanRepository loanRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;
    private final InterestRateService interestRateService;
    private final MeterRegistry meterRegistry;

    @Transactional
    @CacheEvict(value = "bankSummary", allEntries = true)
    public LoanResponseDTO applyForLoan(LoanRequestDTO dto) {
        Account account = accountRepository.findByAccountNumber(dto.getLinkedAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getLinkedAccountNumber()));

        currentUserService.assertCustomerAccess(account.getCustomer().getId(), Permission.MANAGE_LOANS);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE to apply for a loan.");
        }

        BigDecimal principal = dto.getPrincipalAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal annualRate = interestRateService.currentRate(RateCode.forLoan(dto.getLoanType()));
        BigDecimal emi = calculateEmi(principal, annualRate, dto.getTenureMonths());
        LocalDateTime now = LocalDateTime.now();

        Loan loan = new Loan();
        loan.setLoanNumber("LN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        loan.setCustomer(account.getCustomer());
        loan.setLinkedAccount(account);
        loan.setLoanType(dto.getLoanType());
        loan.setPrincipalAmount(principal);
        loan.setAnnualInterestRate(annualRate);
        loan.setTenureMonths(dto.getTenureMonths());
        loan.setEmiAmount(emi);
        loan.setRemainingPrincipal(principal);
        loan.setEmisPaid(0);
        loan.setStatus(LoanStatus.PENDING);
        loan.setPurpose(dto.getPurpose());
        loan.setCreatedAt(now);
        loan.setUpdatedAt(now);

        meterRegistry.counter("bank.loans.applied").increment();
        return toResponseDTO(loanRepository.save(loan));
    }

    @Transactional
    @CacheEvict(value = "bankSummary", allEntries = true)
    public LoanResponseDTO reviewLoan(String loanNumber, boolean approve) {
        currentUserService.assertPermission(Permission.MANAGE_LOANS);
        Loan pending = loanRepository.findByLoanNumber(loanNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found: " + loanNumber));
        currentUserService.assertCustomerAccess(pending.getCustomer().getId(), Permission.MANAGE_LOANS);
        if (approve) {
            currentUserService.assertWithinApprovalLimit(CurrentUserService.ApprovalKind.LOAN, pending.getPrincipalAmount());
        }
        User reviewer = currentUserService.getCurrentUserOrNull();
        String reviewerEmail = reviewer != null ? reviewer.getEmail() : "SYSTEM";
        return reviewLoanInternal(loanNumber, approve, reviewerEmail);
    }

    @Transactional
    public LoanResponseDTO executeSystemLoanDisbursement(String loanNumber, String checkerEmail) {
        return reviewLoanInternal(loanNumber, true, checkerEmail);
    }

    private LoanResponseDTO reviewLoanInternal(String loanNumber, boolean approve, String reviewerEmail) {
        Loan loan = loanRepository.findByLoanNumber(loanNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found: " + loanNumber));

        if (loan.getStatus() != LoanStatus.PENDING) {
            throw new InvalidAccountStateException("Only PENDING loans can be reviewed.");
        }

        LocalDateTime now = LocalDateTime.now();
        loan.setApprovedBy(reviewerEmail);
        loan.setUpdatedAt(now);

        if (!approve) {
            loan.setStatus(LoanStatus.REJECTED);
            return toResponseDTO(loanRepository.save(loan));
        }

        Account account = accountRepository.findByAccountNumberForUpdate(loan.getLinkedAccount().getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Linked account not found"));

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account is not ACTIVE for disbursement.");
        }

        BigDecimal newBalance = account.getBalance().add(loan.getPrincipalAmount());
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        Transaction disbursementTx = new Transaction();
        disbursementTx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        disbursementTx.setType(TransactionType.DEPOSIT);
        disbursementTx.setAmount(loan.getPrincipalAmount());
        disbursementTx.setBalanceAfter(newBalance);
        disbursementTx.setDescription("Loan disbursement (" + loan.getLoanNumber() + ")");
        disbursementTx.setTargetAccount(account);
        disbursementTx.setStatus(TransactionStatus.SUCCESS);
        disbursementTx.setCreatedAt(now);
        transactionRepository.save(disbursementTx);

        loan.setStatus(LoanStatus.APPROVED);
        meterRegistry.counter("bank.loans.approved").increment();
        return toResponseDTO(loanRepository.save(loan));
    }

    @Transactional
    public LoanResponseDTO payEmi(String loanNumber) {
        Loan loan = loanRepository.findByLoanNumber(loanNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found: " + loanNumber));

        currentUserService.assertCustomerAccess(loan.getCustomer().getId(), Permission.MANAGE_LOANS);

        if (loan.getStatus() != LoanStatus.APPROVED) {
            throw new InvalidAccountStateException("EMI payments are only allowed for APPROVED loans.");
        }

        Account account = accountRepository.findByAccountNumberForUpdate(loan.getLinkedAccount().getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Linked account not found"));

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE to pay EMI.");
        }

        double monthlyRate = loan.getAnnualInterestRate().doubleValue() / 1200.0;
        BigDecimal monthlyInterest = loan.getRemainingPrincipal()
                .multiply(BigDecimal.valueOf(monthlyRate))
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal payoffTotal = loan.getRemainingPrincipal().add(monthlyInterest);
        BigDecimal paymentAmount = loan.getEmiAmount().min(payoffTotal).setScale(2, RoundingMode.HALF_UP);

        if (account.getBalance().compareTo(paymentAmount) < 0) {
            throw new InsufficientBalanceException("Insufficient balance for EMI payment. Required: " + paymentAmount);
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().subtract(paymentAmount);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(TransactionType.WITHDRAWAL);
        tx.setAmount(paymentAmount);
        tx.setBalanceAfter(newBalance);
        tx.setDescription("Loan EMI #" + (loan.getEmisPaid() + 1) + " for " + loan.getLoanNumber());
        tx.setSourceAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);

        BigDecimal principalPaid = paymentAmount.subtract(monthlyInterest).max(BigDecimal.ZERO);
        BigDecimal updatedRemaining = loan.getRemainingPrincipal().subtract(principalPaid).max(BigDecimal.ZERO);

        loan.setEmisPaid(loan.getEmisPaid() + 1);
        loan.setRemainingPrincipal(updatedRemaining);
        if (updatedRemaining.compareTo(BigDecimal.ZERO) == 0 || loan.getEmisPaid() >= loan.getTenureMonths()) {
            loan.setRemainingPrincipal(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            loan.setStatus(LoanStatus.CLOSED);
        }
        loan.setUpdatedAt(now);

        return toResponseDTO(loanRepository.save(loan));
    }

    public PagedResponseDTO<LoanResponseDTO> getLoans(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        User user = currentUserService.getCurrentUserOrNull();

        Page<LoanResponseDTO> loanPage;
        if (user == null || currentUserService.isStaff(user)) {
            loanPage = loanRepository.findByCustomerHomeBranchIdIn(currentUserService.branchesFor(Permission.MANAGE_LOANS), pageable).map(this::toResponseDTO);
        } else {
            if (user.getCustomer() == null) {
                throw new ResourceNotFoundException("No customer profile linked to this user.");
            }
            loanPage = loanRepository.findByCustomerId(user.getCustomer().getId(), pageable).map(this::toResponseDTO);
        }
        return PagedResponseDTO.from(loanPage);
    }

    private BigDecimal calculateEmi(BigDecimal principal, BigDecimal annualRate, int months) {
        double p = principal.doubleValue();
        double r = annualRate.doubleValue() / 1200.0;
        if (r == 0.0) {
            return principal.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
        }
        double factor = Math.pow(1 + r, months);
        double emi = (p * r * factor) / (factor - 1);
        return BigDecimal.valueOf(emi).setScale(2, RoundingMode.HALF_UP);
    }

    public LoanResponseDTO toResponseDTO(Loan loan) {
        return new LoanResponseDTO(
                loan.getId(),
                loan.getLoanNumber(),
                loan.getCustomer().getId(),
                loan.getCustomer().getFullName(),
                loan.getLinkedAccount().getAccountNumber(),
                loan.getLoanType(),
                loan.getPrincipalAmount(),
                loan.getAnnualInterestRate(),
                loan.getTenureMonths(),
                loan.getEmiAmount(),
                loan.getRemainingPrincipal(),
                loan.getEmisPaid(),
                loan.getStatus(),
                loan.getPurpose(),
                loan.getApprovedBy(),
                loan.getCreatedAt(),
                loan.getUpdatedAt()
        );
    }
}
