package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.AccountApplicationDTO;
import com.example.bankingmanagement.dto.AccountRequestDTO;
import com.example.bankingmanagement.dto.AccountResponseDTO;
import com.example.bankingmanagement.dto.AccountReviewDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.exception.UnauthorizedActionException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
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
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CustomerService customerService;
    private final CurrentUserService currentUserService;
    private final NotificationService notificationService;

    @Transactional
    public AccountResponseDTO createAccount(AccountRequestDTO dto) {
        Long targetCustomerId = resolveTargetCustomerId(dto.getCustomerId());
        Customer customer = customerService.findCustomerEntityById(targetCustomerId);

        BigDecimal initialBalance = dto.getInitialDeposit() != null
                ? dto.getInitialDeposit().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        LocalDateTime now = LocalDateTime.now();

        Account account = new Account();
        account.setAccountNumber(generateUniqueAccountNumber());
        account.setAccountType(dto.getAccountType());
        account.setBalance(initialBalance);
        account.setStatus(AccountStatus.ACTIVE);
        account.setCustomer(customer);
        account.setCreatedAt(now);
        account.setUpdatedAt(now);

        // Money for the opening balance has to come from somewhere real: one of the customer's own
        // accounts, or cash taken at the counter by staff with the cash permission.
        Account funding = null;
        if (initialBalance.compareTo(BigDecimal.ZERO) > 0) {
            if (dto.getFundingAccountNumber() != null && !dto.getFundingAccountNumber().isBlank()) {
                funding = accountRepository.findByAccountNumberForUpdate(dto.getFundingAccountNumber().trim())
                        .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getFundingAccountNumber()));
                if (!funding.getCustomer().getId().equals(customer.getId())) {
                    throw new IllegalArgumentException("The opening balance must come from the same customer's account.");
                }
                currentUserService.assertAccountAccess(funding, Permission.PROCESS_TRANSACTIONS);
                if (funding.getStatus() != AccountStatus.ACTIVE) {
                    throw new InvalidAccountStateException("The account you pay from must be active.");
                }
                if (funding.getBalance().compareTo(initialBalance) < 0) {
                    throw new InsufficientBalanceException("Not enough money in " + funding.getAccountNumber()
                            + " for the opening balance. Available: " + funding.getBalance());
                }
            } else {
                User user = currentUserService.getCurrentUserOrNull();
                if (user != null && (!currentUserService.isStaff(user)
                        || !currentUserService.hasPermission(user, Permission.PROCESS_TRANSACTIONS))) {
                    throw new IllegalArgumentException(currentUserService.isStaff(user)
                            ? "Taking a cash opening deposit needs the cash permission. Pay it from an existing account instead."
                            : "Choose one of your accounts to pay the opening balance from, or open the account with ₹0.");
                }
            }
        }

        User actor = currentUserService.getCurrentUserOrNull();
        if (actor != null && !currentUserService.isStaff(actor)) {
            // The customer only applies here. No money moves until an employee approves the account.
            account.setBalance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            account.setStatus(AccountStatus.PENDING);
            if (funding != null) {
                account.setOpeningAmount(initialBalance);
                account.setOpeningFromAccount(funding.getAccountNumber());
            }
            Account application = accountRepository.save(account);
            notificationService.notifyCustomer(customer, "Account application received",
                    "We received your application for a " + label(application) + ". You can use it once a bank employee approves it.",
                    NotificationType.APPROVAL, "IN_APP");
            return toResponseDTO(application);
        }

        // Staff check the customer at the counter, so opening the account is also the approval.
        if (actor != null) {
            account.setReviewedBy(actor.getEmail());
            account.setReviewedAt(now);
        }
        Account savedAccount = accountRepository.save(account);
        if (initialBalance.compareTo(BigDecimal.ZERO) > 0) {
            recordOpeningBalance(savedAccount, funding, initialBalance, now);
        }
        return toResponseDTO(savedAccount);
    }

    /** Takes the opening balance out of the funding account (none means cash) and records it. */
    private void recordOpeningBalance(Account account, Account funding, BigDecimal amount, LocalDateTime now) {
        if (funding != null) {
            funding.setBalance(funding.getBalance().subtract(amount));
            funding.setUpdatedAt(now);
            accountRepository.save(funding);
        }
        Transaction initialTx = new Transaction();
        initialTx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        initialTx.setType(funding != null ? TransactionType.TRANSFER : TransactionType.DEPOSIT);
        initialTx.setAmount(amount);
        initialTx.setBalanceAfter(funding != null ? funding.getBalance() : amount);
        initialTx.setDescription(funding != null
                ? "Opening balance for new account " + account.getAccountNumber()
                : "Initial account opening deposit (cash)");
        initialTx.setSourceAccount(funding);
        initialTx.setTargetAccount(account);
        initialTx.setStatus(TransactionStatus.SUCCESS);
        initialTx.setCreatedAt(now);
        transactionRepository.save(initialTx);
    }

    public PagedResponseDTO<AccountApplicationDTO> getPendingAccounts(int page, int size) {
        return PagedResponseDTO.from(accountRepository
                .findByStatusAndCustomerHomeBranchIdInOrderByCreatedAtAsc(AccountStatus.PENDING,
                        currentUserService.branchesFor(Permission.MANAGE_ACCOUNTS), PageRequest.of(page, size))
                .map(this::toApplicationDTO));
    }

    /** Approves or rejects an account a customer applied for. An approval also moves the opening balance. */
    @Transactional
    public AccountResponseDTO reviewAccount(String accountNumber, AccountReviewDTO dto) {
        currentUserService.assertPermission(Permission.MANAGE_ACCOUNTS);
        User reviewer = currentUserService.requireCurrentUser();

        // Locked, so two employees deciding at the same moment can't both go through.
        Account account = accountRepository.findByAccountNumberForUpdate(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountNumber));
        currentUserService.assertAccountAccess(account, Permission.MANAGE_ACCOUNTS);
        if (account.getStatus() != AccountStatus.PENDING) {
            throw new InvalidAccountStateException("This account isn't waiting for approval. It is " + account.getStatus() + ".");
        }

        boolean approve = Boolean.TRUE.equals(dto.getApprove());
        String remarks = dto.getRemarks() == null || dto.getRemarks().isBlank() ? null : dto.getRemarks().trim();
        if (!approve && remarks == null) {
            throw new IllegalArgumentException("Give a reason for rejecting, so the customer knows what to fix.");
        }

        LocalDateTime now = LocalDateTime.now();
        account.setReviewedBy(reviewer.getEmail());
        account.setReviewedAt(now);
        account.setReviewRemarks(remarks);
        account.setUpdatedAt(now);

        if (!approve) {
            account.setStatus(AccountStatus.REJECTED);
            Account rejected = accountRepository.save(account);
            notificationService.notifyCustomer(account.getCustomer(), "Account application rejected",
                    "Your application for a " + label(account) + " was not approved. Reason: " + remarks,
                    NotificationType.APPROVAL, "IN_APP");
            return toResponseDTO(rejected);
        }

        account.setStatus(AccountStatus.ACTIVE);
        String openingNote = "";
        BigDecimal opening = account.getOpeningAmount();
        if (opening != null && opening.compareTo(BigDecimal.ZERO) > 0) {
            Account funding = accountRepository.findByAccountNumberForUpdate(account.getOpeningFromAccount()).orElse(null);
            // The money may be gone since the customer applied. That is no reason to refuse the account.
            if (funding != null && funding.getStatus() == AccountStatus.ACTIVE
                    && funding.getCustomer().getId().equals(account.getCustomer().getId())
                    && funding.getBalance().compareTo(opening) >= 0) {
                account.setBalance(opening);
                recordOpeningBalance(account, funding, opening, now);
                openingNote = " Your opening balance of ₹" + opening + " was moved in.";
            } else {
                openingNote = " It opened with ₹0, because the opening balance of ₹" + opening
                        + " could not be moved from " + account.getOpeningFromAccount() + ".";
            }
        }
        Account approved = accountRepository.save(account);
        notificationService.notifyCustomer(account.getCustomer(), "Account approved",
                "Your " + label(account) + " is ready to use." + openingNote,
                NotificationType.APPROVAL, "IN_APP");
        return toResponseDTO(approved);
    }

    private static String label(Account account) {
        return account.getAccountType().name().toLowerCase() + " account " + account.getAccountNumber();
    }

    private static boolean isApplication(Account account) {
        return account.getStatus() == AccountStatus.PENDING || account.getStatus() == AccountStatus.REJECTED;
    }

    public PagedResponseDTO<AccountResponseDTO> getAllAccounts(int page, int size, String sortBy, String sortDir) {
        // Only known columns can be sorted on; anything else falls back to id.
        if (!java.util.Set.of("id", "accountNumber", "accountType", "balance", "status", "createdAt", "updatedAt").contains(sortBy)) {
            sortBy = "id";
        }
        Sort sort = "desc".equalsIgnoreCase(sortDir)
                ? Sort.by(sortBy).descending()
                : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);

        User currentUser = currentUserService.getCurrentUserOrNull();
        Page<AccountResponseDTO> accountPage;
        if (currentUser == null || currentUserService.isStaff(currentUser)) {
            // Tellers look accounts up to serve customers at the counter.
            accountPage = accountRepository.findByCustomerHomeBranchIdIn(
                    currentUserService.branchesFor(Permission.MANAGE_ACCOUNTS, Permission.PROCESS_TRANSACTIONS), pageable)
                    .map(this::toResponseDTO);
        } else {
            if (currentUser.getCustomer() == null) {
                throw new ResourceNotFoundException("No customer profile linked to this user.");
            }
            accountPage = accountRepository.findByCustomerOrJointHolder(currentUser.getCustomer().getId(), pageable)
                    .map(this::toResponseDTO);
        }
        return PagedResponseDTO.from(accountPage);
    }

    public PagedResponseDTO<AccountResponseDTO> getAccountsByCustomer(Long customerId, int page, int size) {
        currentUserService.assertCustomerAccess(customerId, Permission.MANAGE_ACCOUNTS);
        customerService.findCustomerEntityById(customerId);
        Pageable pageable = PageRequest.of(page, size, Sort.by("id").ascending());
        Page<Account> accounts = currentUserService.isStaff(currentUserService.requireCurrentUser())
                ? accountRepository.findByCustomerOrJointHolderInBranches(
                        customerId, currentUserService.branchesFor(Permission.MANAGE_ACCOUNTS), pageable)
                : accountRepository.findByCustomerOrJointHolder(customerId, pageable);
        return PagedResponseDTO.from(accounts.map(this::toResponseDTO));
    }

    public AccountResponseDTO getAccountByNumber(String accountNumber) {
        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountNumber));
        currentUserService.assertAccountAccess(account, Permission.MANAGE_ACCOUNTS);
        return toResponseDTO(account);
    }

    @Transactional
    public AccountResponseDTO addJointHolder(String accountNumber, Long secondaryCustomerId) {
        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountNumber));
        currentUserService.assertCustomerAccess(account.getCustomer().getId(), Permission.MANAGE_ACCOUNTS);

        if (isApplication(account)) {
            throw new InvalidAccountStateException("A joint holder can be added once the account is approved.");
        }
        if (account.getCustomer().getId().equals(secondaryCustomerId)) {
            throw new IllegalArgumentException("Primary holder cannot be added as a joint holder.");
        }
        // Staff can only add someone from their own branch, so they can't look up other branches' customers here.
        if (currentUserService.isStaff(currentUserService.requireCurrentUser())) {
            currentUserService.assertCustomerAccess(secondaryCustomerId, Permission.MANAGE_ACCOUNTS);
        }
        Customer secondary = customerService.findCustomerEntityById(secondaryCustomerId);
        account.getJointHolders().add(secondary);
        account.setUpdatedAt(LocalDateTime.now());
        return toResponseDTO(accountRepository.save(account));
    }

    @Transactional
    public AccountResponseDTO updateAccountStatus(String accountNumber, AccountStatus newStatus) {
        currentUserService.assertPermission(Permission.MANAGE_ACCOUNTS);

        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountNumber));
        currentUserService.assertAccountAccess(account, Permission.MANAGE_ACCOUNTS);

        // Approving also moves the opening balance and tells the customer, so it can't be done from here.
        if (isApplication(account)) {
            throw new InvalidAccountStateException(account.getStatus() == AccountStatus.PENDING
                    ? "This account is waiting for approval. Approve or reject it instead."
                    : "This application was rejected. The customer can apply again.");
        }
        if (newStatus == AccountStatus.PENDING || newStatus == AccountStatus.REJECTED) {
            throw new IllegalArgumentException("An open account can only be made active, frozen or closed.");
        }
        if (account.getStatus() == AccountStatus.CLOSED) {
            throw new InvalidAccountStateException("A closed account cannot be modified.");
        }
        if (newStatus == AccountStatus.CLOSED && account.getBalance().compareTo(BigDecimal.ZERO) > 0) {
            throw new InvalidAccountStateException("Withdraw or transfer remaining balance before closing account.");
        }

        account.setStatus(newStatus);
        account.setUpdatedAt(LocalDateTime.now());
        return toResponseDTO(accountRepository.save(account));
    }

    private Long resolveTargetCustomerId(Long requestedCustomerId) {
        User currentUser = currentUserService.getCurrentUserOrNull();
        if (currentUser == null || currentUserService.isStaff(currentUser)) {
            currentUserService.assertPermission(Permission.MANAGE_ACCOUNTS);
            if (requestedCustomerId == null) {
                throw new IllegalArgumentException("customerId is required when creating an account as staff.");
            }
            currentUserService.assertCustomerAccess(requestedCustomerId, Permission.MANAGE_ACCOUNTS);
            return requestedCustomerId;
        }
        if (currentUser.getCustomer() == null) {
            throw new ResourceNotFoundException("No customer profile linked to this user.");
        }
        Long ownCustomerId = currentUser.getCustomer().getId();
        if (requestedCustomerId != null && !requestedCustomerId.equals(ownCustomerId)) {
            throw new UnauthorizedActionException("You can only open accounts for your own customer profile.");
        }
        return ownCustomerId;
    }

    private String generateUniqueAccountNumber() {
        String candidate;
        do {
            long suffix = 10_000_000L + Math.abs(RANDOM.nextLong()) % 90_000_000L;
            candidate = "1001" + suffix;
        } while (accountRepository.existsByAccountNumber(candidate));
        return candidate;
    }

    public AccountResponseDTO toResponseDTO(Account account) {
        java.util.List<String> jointNames = account.getJointHolders() == null
                ? java.util.List.of()
                : account.getJointHolders().stream().map(Customer::getFullName).toList();
        return new AccountResponseDTO(
                account.getId(),
                account.getAccountNumber(),
                account.getAccountType(),
                account.getBalance(),
                account.getStatus(),
                account.getCustomer().getId(),
                account.getCustomer().getFullName(),
                jointNames,
                account.getCreatedAt(),
                account.getUpdatedAt(),
                account.getOpeningAmount(),
                account.getOpeningFromAccount(),
                account.getReviewedBy(),
                account.getReviewedAt(),
                account.getReviewRemarks(),
                account.getCustomer().getHomeBranch().getName(),
                account.getCustomer().getHomeBranch().getIfscCode()
        );
    }

    private AccountApplicationDTO toApplicationDTO(Account account) {
        Customer c = account.getCustomer();
        return new AccountApplicationDTO(
                account.getId(), account.getAccountNumber(), account.getAccountType(),
                account.getOpeningAmount(), account.getOpeningFromAccount(), account.getCreatedAt(),
                c.getId(), c.getFullName(), c.getEmail(), c.getPhone(), c.getPanNumber(), c.getDateOfBirth(), c.getAddress()
        );
    }
}
