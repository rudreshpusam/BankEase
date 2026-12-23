package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.dto.SipRequestDTO;
import com.example.bankingmanagement.dto.SipResponseDTO;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.SipPlanRepository;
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
public class SipService {

    private final SipPlanRepository sipRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;

    @Transactional
    public SipResponseDTO createSip(SipRequestDTO dto) {
        Account account = accountRepository.findByAccountNumberForUpdate(dto.getLinkedAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getLinkedAccountNumber()));

        currentUserService.assertCustomerAccess(account.getCustomer().getId(), Permission.MANAGE_INVESTMENTS);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE to start a SIP.");
        }

        BigDecimal monthlyAmount = dto.getMonthlyAmount().setScale(2, RoundingMode.HALF_UP);
        if (account.getBalance().compareTo(monthlyAmount) < 0) {
            throw new InsufficientBalanceException("Insufficient balance for first SIP installment.");
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().subtract(monthlyAmount);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        String sipNumber = "SIP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        SipPlan sip = new SipPlan();
        sip.setSipNumber(sipNumber);
        sip.setCustomer(account.getCustomer());
        sip.setLinkedAccount(account);
        sip.setFundName(dto.getFundName());
        sip.setMonthlyAmount(monthlyAmount);
        sip.setTotalInstallments(dto.getTotalInstallments());
        sip.setInstallmentsPaid(1);
        sip.setTotalInvested(monthlyAmount);
        sip.setEstimatedValue(monthlyAmount);
        sip.setExpectedAnnualReturn(new BigDecimal("12.00"));
        sip.setStatus(dto.getTotalInstallments() <= 1 ? PlanStatus.COMPLETED : PlanStatus.ACTIVE);
        sip.setNextInstallmentDate(LocalDate.now().plusMonths(1));
        sip.setCreatedAt(now);

        SipPlan savedSip = sipRepository.save(sip);

        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(TransactionType.WITHDRAWAL);
        tx.setAmount(monthlyAmount);
        tx.setBalanceAfter(newBalance);
        tx.setDescription("SIP installment #1 (" + sipNumber + " - " + dto.getFundName() + ")");
        tx.setSourceAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);

        return toResponseDTO(savedSip);
    }

    @Transactional
    public SipResponseDTO executeInstallment(String sipNumber) {
        SipPlan sip = sipRepository.findBySipNumber(sipNumber)
                .orElseThrow(() -> new ResourceNotFoundException("SIP not found: " + sipNumber));

        currentUserService.assertCustomerAccess(sip.getCustomer().getId(), Permission.MANAGE_INVESTMENTS);
        if (sip.getStatus() != PlanStatus.ACTIVE) {
            throw new InvalidAccountStateException("SIP must be ACTIVE to process an installment.");
        }

        Account account = accountRepository.findByAccountNumberForUpdate(sip.getLinkedAccount().getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Linked account not found"));

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE.");
        }
        if (account.getBalance().compareTo(sip.getMonthlyAmount()) < 0) {
            throw new InsufficientBalanceException("Insufficient balance for SIP installment.");
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().subtract(sip.getMonthlyAmount());
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        int paidCount = sip.getInstallmentsPaid() + 1;
        BigDecimal totalInvested = sip.getTotalInvested().add(sip.getMonthlyAmount());
        // Apply 1% monthly compounded simulated NAV growth on prior value + new installment
        BigDecimal updatedEstimate = sip.getEstimatedValue()
                .multiply(new BigDecimal("1.01"))
                .add(sip.getMonthlyAmount())
                .setScale(2, RoundingMode.HALF_UP);

        sip.setInstallmentsPaid(paidCount);
        sip.setTotalInvested(totalInvested);
        sip.setEstimatedValue(updatedEstimate);
        sip.setNextInstallmentDate(LocalDate.now().plusMonths(1));
        if (paidCount >= sip.getTotalInstallments()) {
            sip.setStatus(PlanStatus.COMPLETED);
        }

        SipPlan savedSip = sipRepository.save(sip);

        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(TransactionType.WITHDRAWAL);
        tx.setAmount(sip.getMonthlyAmount());
        tx.setBalanceAfter(newBalance);
        tx.setDescription("SIP installment #" + paidCount + " (" + sipNumber + ")");
        tx.setSourceAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);

        return toResponseDTO(savedSip);
    }

    @Transactional
    public SipResponseDTO updateStatus(String sipNumber, PlanStatus newStatus) {
        SipPlan sip = sipRepository.findBySipNumber(sipNumber)
                .orElseThrow(() -> new ResourceNotFoundException("SIP not found: " + sipNumber));

        currentUserService.assertCustomerAccess(sip.getCustomer().getId(), Permission.MANAGE_INVESTMENTS);
        if (sip.getStatus() == PlanStatus.COMPLETED || sip.getStatus() == PlanStatus.CANCELLED) {
            throw new InvalidAccountStateException("Completed or cancelled SIPs cannot be modified.");
        }
        sip.setStatus(newStatus);
        return toResponseDTO(sipRepository.save(sip));
    }

    public PagedResponseDTO<SipResponseDTO> getSips(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        User user = currentUserService.getCurrentUserOrNull();

        Page<SipResponseDTO> sipPage;
        if (user == null || currentUserService.isStaff(user)) {
            sipPage = sipRepository.findByCustomerHomeBranchIdIn(currentUserService.branchesFor(Permission.MANAGE_INVESTMENTS), pageable).map(this::toResponseDTO);
        } else {
            if (user.getCustomer() == null) {
                throw new ResourceNotFoundException("No customer profile linked to this user.");
            }
            sipPage = sipRepository.findByCustomerId(user.getCustomer().getId(), pageable).map(this::toResponseDTO);
        }
        return PagedResponseDTO.from(sipPage);
    }

    private SipResponseDTO toResponseDTO(SipPlan sip) {
        return new SipResponseDTO(
                sip.getId(),
                sip.getSipNumber(),
                sip.getCustomer().getId(),
                sip.getCustomer().getFullName(),
                sip.getLinkedAccount().getAccountNumber(),
                sip.getFundName(),
                sip.getMonthlyAmount(),
                sip.getTotalInstallments(),
                sip.getInstallmentsPaid(),
                sip.getTotalInvested(),
                sip.getEstimatedValue(),
                sip.getExpectedAnnualReturn(),
                sip.getStatus(),
                sip.getNextInstallmentDate(),
                sip.getCreatedAt()
        );
    }
}
