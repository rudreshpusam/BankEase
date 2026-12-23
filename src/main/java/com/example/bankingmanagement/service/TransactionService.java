package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.DepositWithdrawRequestDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.dto.TransactionResponseDTO;
import com.example.bankingmanagement.dto.TransferRequestDTO;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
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
public class TransactionService {

    private static final BigDecimal LOW_BALANCE_ALERT_THRESHOLD = new BigDecimal("1000.00");

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;
    private final NotificationService notificationService;
    private final MeterRegistry meterRegistry;
    private final HighValueGuard highValueGuard;

    @Transactional
    @CacheEvict(value = "bankSummary", allEntries = true)
    public TransactionResponseDTO deposit(DepositWithdrawRequestDTO request) {
        assertCounterStaff("deposit cash");
        // Cash can be paid in at any branch. The reply leaves out the balance when the account belongs to
        // another branch. Taking money out, and seeing the account, stays with the home branch.
        currentUserService.requireOwnBranches();
        Account account = lockAccount(request.getAccountNumber());
        ensureActive(account);

        BigDecimal amount = normalizeAmount(request.getAmount());
        BigDecimal newBalance = account.getBalance().add(amount);
        LocalDateTime now = LocalDateTime.now();

        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        Transaction tx = new Transaction();
        tx.setReferenceNumber(generateReference());
        tx.setType(TransactionType.DEPOSIT);
        tx.setAmount(amount);
        tx.setBalanceAfter(newBalance);
        tx.setDescription(request.getDescription() != null && !request.getDescription().isBlank()
                ? request.getDescription()
                : "Cash/Online Deposit");
        tx.setTargetAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);

        Transaction saved = transactionRepository.save(tx);
        meterRegistry.counter("bank.deposits.count").increment();
        notificationService.notifyCustomer(account.getCustomer(), "Account Credited",
                "INR " + amount + " credited to " + account.getAccountNumber() + ". Balance: INR " + newBalance,
                NotificationType.CREDIT, "EMAIL");
        return toResponseDTO(saved);
    }

    @Transactional
    @CacheEvict(value = "bankSummary", allEntries = true)
    public TransactionResponseDTO withdraw(DepositWithdrawRequestDTO request) {
        assertCounterStaff("withdraw cash");
        Account account = lockAccount(request.getAccountNumber());
        currentUserService.assertAccountAccess(account, Permission.PROCESS_TRANSACTIONS);
        ensureActive(account);

        BigDecimal amount = normalizeAmount(request.getAmount());
        if (account.getBalance().compareTo(amount) < 0) {
            throw new InsufficientBalanceException(
                    "Insufficient balance in account " + account.getAccountNumber()
                            + ". Available: " + account.getBalance());
        }

        BigDecimal newBalance = account.getBalance().subtract(amount);
        LocalDateTime now = LocalDateTime.now();

        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        Transaction tx = new Transaction();
        tx.setReferenceNumber(generateReference());
        tx.setType(TransactionType.WITHDRAWAL);
        tx.setAmount(amount);
        tx.setBalanceAfter(newBalance);
        tx.setDescription(request.getDescription() != null && !request.getDescription().isBlank()
                ? request.getDescription()
                : "Account Withdrawal");
        tx.setSourceAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);

        Transaction saved = transactionRepository.save(tx);
        meterRegistry.counter("bank.withdrawals.count").increment();
        notifyDebitAndLowBalance(account, amount, newBalance);
        return toResponseDTO(saved);
    }

    @Transactional
    @CacheEvict(value = "bankSummary", allEntries = true)
    public TransactionResponseDTO transfer(TransferRequestDTO request) {
        BigDecimal amount = normalizeAmount(request.getAmount());
        highValueGuard.check(amount, request.getOtpCode());
        return executeTransferInternal(request.getFromAccountNumber(), request.getToAccountNumber(),
                amount, request.getDescription(), true);
    }

    @Transactional
    public TransactionResponseDTO executeApprovedSystemTransfer(
            String fromAccNum, String toAccNum, BigDecimal amount, String description) {
        return executeTransferInternal(fromAccNum, toAccNum, normalizeAmount(amount), description, false);
    }

    /**
     * Cash only moves at a branch counter, so deposits and withdrawals are done by staff with the
     * cash permission. Customers move money by transfer, UPI or payments.
     */
    private void assertCounterStaff(String action) {
        User user = currentUserService.getCurrentUserOrNull();
        if (user != null && !currentUserService.isStaff(user)) {
            throw new com.example.bankingmanagement.exception.UnauthorizedActionException(
                    "Customers can't " + action + " online. Visit a branch, or move money by transfer or UPI.");
        }
        currentUserService.assertPermission(Permission.PROCESS_TRANSACTIONS);
    }

    private TransactionResponseDTO executeTransferInternal(
            String fromAccNum, String toAccNum, BigDecimal amount, String description, boolean enforceCallerAccess) {

        if (fromAccNum.equals(toAccNum)) {
            throw new IllegalArgumentException("Source and destination account numbers must be different.");
        }

        // Acquire row locks in deterministic order to avoid deadlocks under concurrent transfers.
        Account sourceAccount;
        Account targetAccount;
        if (fromAccNum.compareTo(toAccNum) < 0) {
            sourceAccount = lockAccount(fromAccNum);
            targetAccount = lockAccount(toAccNum);
        } else {
            targetAccount = lockAccount(toAccNum);
            sourceAccount = lockAccount(fromAccNum);
        }

        if (enforceCallerAccess) {
            currentUserService.assertAccountAccess(sourceAccount, Permission.PROCESS_TRANSACTIONS);
        }
        ensureActive(sourceAccount);
        ensureActive(targetAccount);

        if (sourceAccount.getBalance().compareTo(amount) < 0) {
            throw new InsufficientBalanceException(
                    "Insufficient balance in source account " + sourceAccount.getAccountNumber()
                            + ". Available: " + sourceAccount.getBalance());
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newSourceBalance = sourceAccount.getBalance().subtract(amount);
        BigDecimal newTargetBalance = targetAccount.getBalance().add(amount);

        sourceAccount.setBalance(newSourceBalance);
        sourceAccount.setUpdatedAt(now);
        targetAccount.setBalance(newTargetBalance);
        targetAccount.setUpdatedAt(now);

        accountRepository.save(sourceAccount);
        accountRepository.save(targetAccount);

        Transaction tx = new Transaction();
        tx.setReferenceNumber(generateReference());
        tx.setType(TransactionType.TRANSFER);
        tx.setAmount(amount);
        tx.setBalanceAfter(newSourceBalance);
        tx.setDescription(description != null && !description.isBlank()
                ? description
                : "Transfer to " + targetAccount.getAccountNumber());
        tx.setSourceAccount(sourceAccount);
        tx.setTargetAccount(targetAccount);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);

        Transaction saved = transactionRepository.save(tx);
        meterRegistry.counter("bank.transfers.count").increment();
        notifyDebitAndLowBalance(sourceAccount, amount, newSourceBalance);
        notificationService.notifyCustomer(targetAccount.getCustomer(), "Account Credited",
                "INR " + amount + " received in " + targetAccount.getAccountNumber() + " from " + sourceAccount.getAccountNumber(),
                NotificationType.CREDIT, "EMAIL");
        return toResponseDTO(saved);
    }

    public PagedResponseDTO<TransactionResponseDTO> getTransactions(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        User currentUser = currentUserService.getCurrentUserOrNull();

        Page<TransactionResponseDTO> txPage;
        if (currentUser == null || currentUserService.isStaff(currentUser)) {
            txPage = transactionRepository.findInBranches(currentUserService.branchesFor(Permission.PROCESS_TRANSACTIONS), pageable).map(this::toResponseDTO);
        } else {
            if (currentUser.getCustomer() == null) {
                throw new ResourceNotFoundException("No customer profile linked to this user.");
            }
            txPage = transactionRepository.findByCustomerId(currentUser.getCustomer().getId(), pageable)
                    .map(this::toResponseDTO);
        }
        return PagedResponseDTO.from(txPage);
    }

    public PagedResponseDTO<TransactionResponseDTO> getTransactionsByAccount(String accountNumber, int page, int size) {
        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountNumber));
        currentUserService.assertAccountAccess(account, Permission.PROCESS_TRANSACTIONS);

        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        return PagedResponseDTO.from(transactionRepository.findByAccountId(account.getId(), pageable).map(this::toResponseDTO));
    }

    private void notifyDebitAndLowBalance(Account account, BigDecimal amount, BigDecimal newBalance) {
        notificationService.notifyCustomer(account.getCustomer(), "Account Debited",
                "INR " + amount + " debited from " + account.getAccountNumber() + ". Balance: INR " + newBalance,
                NotificationType.DEBIT, "SMS");
        if (newBalance.compareTo(LOW_BALANCE_ALERT_THRESHOLD) < 0) {
            notificationService.notifyCustomer(account.getCustomer(), "Low Balance Alert",
                    "Your account " + account.getAccountNumber() + " balance fell below INR 1,000 (" + newBalance + ").",
                    NotificationType.LOW_BALANCE, "PUSH");
        }
    }

    private Account lockAccount(String accountNumber) {
        return accountRepository.findByAccountNumberForUpdate(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountNumber));
    }

    private void ensureActive(Account account) {
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException(
                    "Account " + account.getAccountNumber() + " is " + account.getStatus() + " and cannot transact.");
        }
    }

    private BigDecimal normalizeAmount(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private String generateReference() {
        return "TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
    }

    public TransactionResponseDTO toResponseDTO(Transaction tx) {
        return new TransactionResponseDTO(
                tx.getId(),
                tx.getReferenceNumber(),
                tx.getType(),
                tx.getAmount(),
                currentUserService.canSeeBalance(tx.balanceAccount()) ? tx.getBalanceAfter() : null,
                tx.getDescription(),
                tx.getSourceAccount() != null ? tx.getSourceAccount().getAccountNumber() : null,
                tx.getTargetAccount() != null ? tx.getTargetAccount().getAccountNumber() : null,
                tx.getStatus(),
                tx.getCreatedAt()
        );
    }
}
