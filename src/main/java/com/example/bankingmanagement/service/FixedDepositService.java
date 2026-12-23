package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.FixedDepositRequestDTO;
import com.example.bankingmanagement.dto.FixedDepositResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.FixedDepositRepository;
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
public class FixedDepositService {

    private final FixedDepositRepository fdRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;
    private final InterestRateService interestRateService;

    @Transactional
    public FixedDepositResponseDTO createFd(FixedDepositRequestDTO dto) {
        Account account = accountRepository.findByAccountNumberForUpdate(dto.getLinkedAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getLinkedAccountNumber()));

        currentUserService.assertCustomerAccess(account.getCustomer().getId(), Permission.MANAGE_INVESTMENTS);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE to open a Fixed Deposit.");
        }

        BigDecimal principal = dto.getPrincipalAmount().setScale(2, RoundingMode.HALF_UP);
        if (account.getBalance().compareTo(principal) < 0) {
            throw new InsufficientBalanceException("Insufficient balance to open FD. Available: " + account.getBalance());
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().subtract(principal);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        String fdNumber = "FD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        BigDecimal rate = interestRateService.currentRate(RateCode.forFixedDeposit(dto.getTenureMonths()));
        BigDecimal maturityAmount = calculateMaturity(principal, rate, dto.getTenureMonths());
        LocalDate startDate = LocalDate.now();

        FixedDeposit fd = new FixedDeposit();
        fd.setFdNumber(fdNumber);
        fd.setCustomer(account.getCustomer());
        fd.setLinkedAccount(account);
        fd.setPrincipalAmount(principal);
        fd.setInterestRate(rate);
        fd.setTenureMonths(dto.getTenureMonths());
        fd.setMaturityAmount(maturityAmount);
        fd.setStatus(FdStatus.ACTIVE);
        fd.setStartDate(startDate);
        fd.setMaturityDate(startDate.plusMonths(dto.getTenureMonths()));
        fd.setCreatedAt(now);

        FixedDeposit savedFd = fdRepository.save(fd);

        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(TransactionType.WITHDRAWAL);
        tx.setAmount(principal);
        tx.setBalanceAfter(newBalance);
        tx.setDescription("Fixed Deposit booking (" + fdNumber + ")");
        tx.setSourceAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);

        return toResponseDTO(savedFd);
    }

    @Transactional
    public FixedDepositResponseDTO withdrawFd(String fdNumber) {
        FixedDeposit fd = fdRepository.findByFdNumber(fdNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Fixed Deposit not found: " + fdNumber));

        currentUserService.assertCustomerAccess(fd.getCustomer().getId(), Permission.MANAGE_INVESTMENTS);
        if (fd.getStatus() != FdStatus.ACTIVE) {
            throw new InvalidAccountStateException("Fixed Deposit is already closed with status: " + fd.getStatus());
        }

        Account account = accountRepository.findByAccountNumberForUpdate(fd.getLinkedAccount().getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Linked account not found"));

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE to credit FD proceeds.");
        }

        boolean matured = !LocalDate.now().isBefore(fd.getMaturityDate());
        BigDecimal payout = matured
                ? fd.getMaturityAmount()
                : fd.getPrincipalAmount();

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().add(payout);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        fd.setStatus(matured ? FdStatus.MATURED : FdStatus.BROKEN);
        FixedDeposit updatedFd = fdRepository.save(fd);

        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(TransactionType.DEPOSIT);
        tx.setAmount(payout);
        tx.setBalanceAfter(newBalance);
        tx.setDescription((matured ? "FD maturity payout (" : "Premature FD withdrawal (") + fdNumber + ")");
        tx.setTargetAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);

        return toResponseDTO(updatedFd);
    }

    public PagedResponseDTO<FixedDepositResponseDTO> getFds(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        User user = currentUserService.getCurrentUserOrNull();

        Page<FixedDepositResponseDTO> fdPage;
        if (user == null || currentUserService.isStaff(user)) {
            fdPage = fdRepository.findByCustomerHomeBranchIdIn(currentUserService.branchesFor(Permission.MANAGE_INVESTMENTS), pageable).map(this::toResponseDTO);
        } else {
            if (user.getCustomer() == null) {
                throw new ResourceNotFoundException("No customer profile linked to this user.");
            }
            fdPage = fdRepository.findByCustomerId(user.getCustomer().getId(), pageable).map(this::toResponseDTO);
        }
        return PagedResponseDTO.from(fdPage);
    }

    private BigDecimal calculateMaturity(BigDecimal principal, BigDecimal annualRate, int months) {
        double p = principal.doubleValue();
        double r = annualRate.doubleValue() / 100.0;
        double years = months / 12.0;
        double amount = p * Math.pow(1 + (r / 4.0), 4.0 * years);
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP);
    }

    private FixedDepositResponseDTO toResponseDTO(FixedDeposit fd) {
        return new FixedDepositResponseDTO(
                fd.getId(),
                fd.getFdNumber(),
                fd.getCustomer().getId(),
                fd.getCustomer().getFullName(),
                fd.getLinkedAccount().getAccountNumber(),
                fd.getPrincipalAmount(),
                fd.getInterestRate(),
                fd.getTenureMonths(),
                fd.getMaturityAmount(),
                fd.getStatus(),
                fd.getStartDate(),
                fd.getMaturityDate(),
                fd.getCreatedAt()
        );
    }
}
