package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.dto.RdRequestDTO;
import com.example.bankingmanagement.dto.RdResponseDTO;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.RecurringDepositRepository;
import com.example.bankingmanagement.repository.TransactionRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RdService {

    private final RecurringDepositRepository rdRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;
    private final InterestRateService interestRateService;

    @Transactional
    public RdResponseDTO createRd(RdRequestDTO dto) {
        Account account = accountRepository.findByAccountNumberForUpdate(dto.getLinkedAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getLinkedAccountNumber()));

        currentUserService.assertAccountAccess(account, Permission.MANAGE_INVESTMENTS);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE to open an RD.");
        }

        BigDecimal installment = dto.getMonthlyInstallment().setScale(2, RoundingMode.HALF_UP);
        if (account.getBalance().compareTo(installment) < 0) {
            throw new InsufficientBalanceException("Insufficient balance for first RD installment.");
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().subtract(installment);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        String rdNumber = "RD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        BigDecimal rate = interestRateService.currentRate(RateCode.forRecurringDeposit(dto.getTenureMonths()));
        BigDecimal maturity = calculateRdMaturity(installment, rate, dto.getTenureMonths());

        RecurringDeposit rd = new RecurringDeposit();
        rd.setRdNumber(rdNumber);
        rd.setCustomer(account.getCustomer());
        rd.setLinkedAccount(account);
        rd.setMonthlyInstallment(installment);
        rd.setTenureMonths(dto.getTenureMonths());
        rd.setInstallmentsPaid(1);
        rd.setTotalDeposited(installment);
        rd.setInterestRate(rate);
        rd.setMaturityAmount(maturity);
        rd.setStatus(FdStatus.ACTIVE);
        rd.setNextInstallmentDate(LocalDate.now().plusMonths(1));
        rd.setMaturityDate(LocalDate.now().plusMonths(dto.getTenureMonths()));
        rd.setCreatedAt(now);

        RecurringDeposit saved = rdRepository.save(rd);
        recordTx(TransactionType.WITHDRAWAL, installment, newBalance,
                "RD installment #1 (" + rdNumber + ")", account, null, now);

        return toDTO(saved);
    }

    @Transactional
    public RdResponseDTO payInstallment(String rdNumber) {
        RecurringDeposit rd = rdRepository.findByRdNumber(rdNumber)
                .orElseThrow(() -> new ResourceNotFoundException("RD not found: " + rdNumber));
        currentUserService.assertCustomerAccess(rd.getCustomer().getId(), Permission.MANAGE_INVESTMENTS);

        if (rd.getStatus() != FdStatus.ACTIVE) {
            throw new InvalidAccountStateException("RD is not ACTIVE.");
        }
        if (rd.getInstallmentsPaid() >= rd.getTenureMonths()) {
            throw new InvalidAccountStateException("All RD installments are already paid.");
        }

        Account account = accountRepository.findByAccountNumberForUpdate(rd.getLinkedAccount().getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Linked account not found"));

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE.");
        }
        if (account.getBalance().compareTo(rd.getMonthlyInstallment()) < 0) {
            throw new InsufficientBalanceException("Insufficient balance for RD installment.");
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().subtract(rd.getMonthlyInstallment());
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        rd.setInstallmentsPaid(rd.getInstallmentsPaid() + 1);
        rd.setTotalDeposited(rd.getTotalDeposited().add(rd.getMonthlyInstallment()));
        rd.setNextInstallmentDate(LocalDate.now().plusMonths(1));
        RecurringDeposit saved = rdRepository.save(rd);

        recordTx(TransactionType.WITHDRAWAL, rd.getMonthlyInstallment(), newBalance,
                "RD installment #" + saved.getInstallmentsPaid() + " (" + rdNumber + ")", account, null, now);

        return toDTO(saved);
    }

    @Transactional
    public RdResponseDTO withdrawRd(String rdNumber) {
        RecurringDeposit rd = rdRepository.findByRdNumber(rdNumber)
                .orElseThrow(() -> new ResourceNotFoundException("RD not found: " + rdNumber));
        currentUserService.assertCustomerAccess(rd.getCustomer().getId(), Permission.MANAGE_INVESTMENTS);

        if (rd.getStatus() != FdStatus.ACTIVE) {
            throw new InvalidAccountStateException("RD is already closed.");
        }

        Account account = accountRepository.findByAccountNumberForUpdate(rd.getLinkedAccount().getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Linked account not found"));

        boolean matured = rd.getInstallmentsPaid() >= rd.getTenureMonths() || !LocalDate.now().isBefore(rd.getMaturityDate());
        BigDecimal payout = matured ? rd.getMaturityAmount() : rd.getTotalDeposited();

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().add(payout);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        rd.setStatus(matured ? FdStatus.MATURED : FdStatus.BROKEN);
        RecurringDeposit saved = rdRepository.save(rd);

        recordTx(TransactionType.DEPOSIT, payout, newBalance,
                (matured ? "RD maturity payout (" : "Premature RD withdrawal (") + rdNumber + ")", null, account, now);

        return toDTO(saved);
    }

    public PagedResponseDTO<RdResponseDTO> getRds(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        User user = currentUserService.getCurrentUserOrNull();
        Page<RdResponseDTO> rdPage;
        if (user == null || currentUserService.isStaff(user)) {
            rdPage = rdRepository.findByCustomerHomeBranchIdInOrderByCreatedAtDesc(currentUserService.branchesFor(Permission.MANAGE_INVESTMENTS), pageable).map(this::toDTO);
        } else {
            rdPage = rdRepository.findByCustomerIdOrderByCreatedAtDesc(user.getCustomer().getId(), pageable).map(this::toDTO);
        }
        return PagedResponseDTO.from(rdPage);
    }

    private BigDecimal calculateRdMaturity(BigDecimal monthly, BigDecimal annualRate, int months) {
        double p = monthly.doubleValue();
        double r = annualRate.doubleValue() / 1200.0;
        double interest = p * (months * (months + 1) / 2.0) * r;
        return BigDecimal.valueOf((p * months) + interest).setScale(2, RoundingMode.HALF_UP);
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

    private RdResponseDTO toDTO(RecurringDeposit r) {
        return new RdResponseDTO(
                r.getId(), r.getRdNumber(), r.getCustomer().getFullName(),
                r.getLinkedAccount().getAccountNumber(), r.getMonthlyInstallment(),
                r.getTenureMonths(), r.getInstallmentsPaid(), r.getTotalDeposited(),
                r.getInterestRate(), r.getMaturityAmount(), r.getStatus(),
                r.getNextInstallmentDate(), r.getMaturityDate(), r.getCreatedAt()
        );
    }
}
