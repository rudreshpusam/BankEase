package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.dto.SwpRequestDTO;
import com.example.bankingmanagement.dto.SwpResponseDTO;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.SwpPlanRepository;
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
public class SwpService {

    private final SwpPlanRepository swpRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;

    @Transactional
    public SwpResponseDTO createSwp(SwpRequestDTO dto) {
        Account account = accountRepository.findByAccountNumberForUpdate(dto.getLinkedAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getLinkedAccountNumber()));

        currentUserService.assertCustomerAccess(account.getCustomer().getId(), Permission.MANAGE_INVESTMENTS);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE to start an SWP.");
        }

        BigDecimal corpus = dto.getInitialCorpus().setScale(2, RoundingMode.HALF_UP);
        BigDecimal withdrawalAmount = dto.getWithdrawalAmount().setScale(2, RoundingMode.HALF_UP);

        if (withdrawalAmount.compareTo(corpus) > 0) {
            throw new IllegalArgumentException("Withdrawal amount cannot exceed initial corpus.");
        }
        if (account.getBalance().compareTo(corpus) < 0) {
            throw new InsufficientBalanceException("Insufficient balance to fund SWP corpus.");
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().subtract(corpus);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        String swpNumber = "SWP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        SwpPlan swp = new SwpPlan();
        swp.setSwpNumber(swpNumber);
        swp.setCustomer(account.getCustomer());
        swp.setLinkedAccount(account);
        swp.setFundName(dto.getFundName());
        swp.setInitialCorpus(corpus);
        swp.setRemainingCorpus(corpus);
        swp.setWithdrawalAmount(withdrawalAmount);
        swp.setFrequency(dto.getFrequency());
        swp.setPayoutsCompleted(0);
        swp.setStatus(PlanStatus.ACTIVE);
        swp.setNextPayoutDate(dto.getFrequency() == SwpFrequency.QUARTERLY
                ? LocalDate.now().plusMonths(3)
                : LocalDate.now().plusMonths(1));
        swp.setCreatedAt(now);

        SwpPlan savedSwp = swpRepository.save(swp);

        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(TransactionType.WITHDRAWAL);
        tx.setAmount(corpus);
        tx.setBalanceAfter(newBalance);
        tx.setDescription("SWP corpus investment (" + swpNumber + " - " + dto.getFundName() + ")");
        tx.setSourceAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);

        return toResponseDTO(savedSwp);
    }

    @Transactional
    public SwpResponseDTO executePayout(String swpNumber) {
        SwpPlan swp = swpRepository.findBySwpNumber(swpNumber)
                .orElseThrow(() -> new ResourceNotFoundException("SWP not found: " + swpNumber));

        currentUserService.assertCustomerAccess(swp.getCustomer().getId(), Permission.MANAGE_INVESTMENTS);
        if (swp.getStatus() != PlanStatus.ACTIVE) {
            throw new InvalidAccountStateException("SWP must be ACTIVE to process payout.");
        }
        if (swp.getNextPayoutDate() != null && swp.getNextPayoutDate().isAfter(java.time.LocalDate.now())) {
            throw new InvalidAccountStateException("The next payout for " + swpNumber + " is due on "
                    + swp.getNextPayoutDate() + ". It can't be paid early.");
        }

        Account account = accountRepository.findByAccountNumberForUpdate(swp.getLinkedAccount().getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Linked account not found"));

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE.");
        }

        BigDecimal payout = swp.getWithdrawalAmount().min(swp.getRemainingCorpus()).setScale(2, RoundingMode.HALF_UP);
        if (payout.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAccountStateException("SWP corpus is already depleted.");
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().add(payout);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        BigDecimal remaining = swp.getRemainingCorpus().subtract(payout).setScale(2, RoundingMode.HALF_UP);
        swp.setRemainingCorpus(remaining);
        swp.setPayoutsCompleted(swp.getPayoutsCompleted() + 1);
        swp.setNextPayoutDate(swp.getFrequency() == SwpFrequency.QUARTERLY
                ? LocalDate.now().plusMonths(3)
                : LocalDate.now().plusMonths(1));
        if (remaining.compareTo(BigDecimal.ZERO) == 0) {
            swp.setStatus(PlanStatus.COMPLETED);
        }

        SwpPlan savedSwp = swpRepository.save(swp);

        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(TransactionType.DEPOSIT);
        tx.setAmount(payout);
        tx.setBalanceAfter(newBalance);
        tx.setDescription("SWP payout #" + savedSwp.getPayoutsCompleted() + " (" + swpNumber + ")");
        tx.setTargetAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);

        return toResponseDTO(savedSwp);
    }

    @Transactional
    public SwpResponseDTO updateStatus(String swpNumber, PlanStatus newStatus) {
        SwpPlan swp = swpRepository.findBySwpNumber(swpNumber)
                .orElseThrow(() -> new ResourceNotFoundException("SWP not found: " + swpNumber));

        currentUserService.assertCustomerAccess(swp.getCustomer().getId(), Permission.MANAGE_INVESTMENTS);
        if (swp.getStatus() == PlanStatus.COMPLETED || swp.getStatus() == PlanStatus.CANCELLED) {
            throw new InvalidAccountStateException("Completed or cancelled SWPs cannot be modified.");
        }
        swp.setStatus(newStatus);
        return toResponseDTO(swpRepository.save(swp));
    }

    public PagedResponseDTO<SwpResponseDTO> getSwps(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        User user = currentUserService.getCurrentUserOrNull();

        Page<SwpResponseDTO> swpPage;
        if (user == null || currentUserService.isStaff(user)) {
            swpPage = swpRepository.findByCustomerHomeBranchIdIn(currentUserService.branchesFor(Permission.MANAGE_INVESTMENTS), pageable).map(this::toResponseDTO);
        } else {
            if (user.getCustomer() == null) {
                throw new ResourceNotFoundException("No customer profile linked to this user.");
            }
            swpPage = swpRepository.findByCustomerId(user.getCustomer().getId(), pageable).map(this::toResponseDTO);
        }
        return PagedResponseDTO.from(swpPage);
    }

    private SwpResponseDTO toResponseDTO(SwpPlan swp) {
        return new SwpResponseDTO(
                swp.getId(),
                swp.getSwpNumber(),
                swp.getCustomer().getId(),
                swp.getCustomer().getFullName(),
                swp.getLinkedAccount().getAccountNumber(),
                swp.getFundName(),
                swp.getInitialCorpus(),
                swp.getRemainingCorpus(),
                swp.getWithdrawalAmount(),
                swp.getFrequency(),
                swp.getPayoutsCompleted(),
                swp.getStatus(),
                swp.getNextPayoutDate(),
                swp.getCreatedAt()
        );
    }
}
