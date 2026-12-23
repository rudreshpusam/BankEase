package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.ExternalTransferRequestDTO;
import com.example.bankingmanagement.dto.ExternalTransferResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.ExternalTransferRepository;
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
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ExternalTransferService {

    private final ExternalTransferRepository externalTransferRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;
    private final NotificationService notificationService;
    private final HighValueGuard highValueGuard;

    @Transactional
    public ExternalTransferResponseDTO initiateTransfer(ExternalTransferRequestDTO dto) {
        Account account = accountRepository.findByAccountNumberForUpdate(dto.getSourceAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getSourceAccountNumber()));

        currentUserService.assertAccountAccess(account, Permission.PROCESS_TRANSACTIONS);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Source account must be ACTIVE.");
        }

        BigDecimal amount = dto.getAmount().setScale(2, RoundingMode.HALF_UP);
        validateRailRules(dto.getRail(), amount);
        highValueGuard.check(amount, dto.getOtpCode());
        BigDecimal fee = feeForRail(dto.getRail());
        BigDecimal totalDebit = amount.add(fee);

        if (account.getBalance().compareTo(totalDebit) < 0) {
            throw new InsufficientBalanceException("Insufficient balance including fee (" + totalDebit + ").");
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().subtract(totalDebit);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        String ref = dto.getRail().name() + "-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase();
        boolean instant = dto.getRail() == TransferRail.IMPS;

        ExternalTransfer ext = new ExternalTransfer();
        ext.setReferenceNumber(ref);
        ext.setSourceAccount(account);
        ext.setBeneficiaryName(dto.getBeneficiaryName());
        ext.setDestinationAccountNumber(dto.getDestinationAccountNumber());
        ext.setDestinationBankName(dto.getDestinationBankName());
        ext.setRoutingCode(dto.getRoutingCode().toUpperCase());
        ext.setRail(dto.getRail());
        ext.setCurrency(dto.getCurrency() != null && !dto.getCurrency().isBlank() ? dto.getCurrency().toUpperCase() : "INR");
        ext.setAmount(amount);
        ext.setFee(fee);
        ext.setClearingStatus(instant ? ClearingStatus.SETTLED : ClearingStatus.INITIATED);
        ext.setRemarks(dto.getRemarks());
        ext.setCreatedAt(now);
        ext.setSettledAt(instant ? now : null);

        ExternalTransfer saved = externalTransferRepository.save(ext);

        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(TransactionType.WITHDRAWAL);
        tx.setAmount(totalDebit);
        tx.setBalanceAfter(newBalance);
        tx.setDescription(dto.getRail() + " transfer to " + dto.getBeneficiaryName() + " (" + ref + ")");
        tx.setSourceAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);

        notificationService.notifyCustomer(account.getCustomer(), dto.getRail() + " Transfer Initiated",
                "External transfer " + ref + " of " + amount + " (" + saved.getClearingStatus() + ").",
                NotificationType.DEBIT, "EMAIL");

        return toDTO(saved);
    }

    @Transactional
    public ExternalTransferResponseDTO settleTransfer(String referenceNumber) {
        currentUserService.assertPermission(Permission.PROCESS_TRANSACTIONS);
        ExternalTransfer ext = externalTransferRepository.findByReferenceNumber(referenceNumber)
                .orElseThrow(() -> new ResourceNotFoundException("External transfer not found: " + referenceNumber));
        currentUserService.assertAccountAccess(ext.getSourceAccount(), Permission.PROCESS_TRANSACTIONS);
        if (ext.getClearingStatus() != ClearingStatus.INITIATED) {
            throw new InvalidAccountStateException("Transfer is already " + ext.getClearingStatus());
        }
        ext.setClearingStatus(ClearingStatus.SETTLED);
        ext.setSettledAt(LocalDateTime.now());
        return toDTO(externalTransferRepository.save(ext));
    }

    public PagedResponseDTO<ExternalTransferResponseDTO> getTransfers(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        User user = currentUserService.getCurrentUserOrNull();
        Page<ExternalTransferResponseDTO> transferPage;
        if (user == null || currentUserService.isStaff(user)) {
            transferPage = externalTransferRepository.findBySourceAccountCustomerHomeBranchIdInOrderByCreatedAtDesc(currentUserService.branchesFor(Permission.PROCESS_TRANSACTIONS), pageable).map(this::toDTO);
        } else {
            if (user.getCustomer() == null) {
                throw new ResourceNotFoundException("No customer profile linked to this user.");
            }
            transferPage = externalTransferRepository
                    .findBySourceAccountCustomerIdOrderByCreatedAtDesc(user.getCustomer().getId(), pageable)
                    .map(this::toDTO);
        }
        return PagedResponseDTO.from(transferPage);
    }

    private void validateRailRules(TransferRail rail, BigDecimal amount) {
        if (rail == TransferRail.IMPS && amount.compareTo(new BigDecimal("500000.00")) > 0) {
            throw new IllegalArgumentException("IMPS maximum limit is 5,00,000.00.");
        }
        if (rail == TransferRail.RTGS && amount.compareTo(new BigDecimal("200000.00")) < 0) {
            throw new IllegalArgumentException("RTGS requires a minimum amount of 2,00,000.00.");
        }
    }

    private BigDecimal feeForRail(TransferRail rail) {
        return switch (rail) {
            case NEFT -> BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            case IMPS -> new BigDecimal("5.00");
            case RTGS -> new BigDecimal("25.00");
            case SWIFT -> new BigDecimal("500.00");
        };
    }

    private ExternalTransferResponseDTO toDTO(ExternalTransfer e) {
        return new ExternalTransferResponseDTO(
                e.getId(), e.getReferenceNumber(), e.getSourceAccount().getAccountNumber(),
                e.getBeneficiaryName(), e.getDestinationAccountNumber(), e.getDestinationBankName(),
                e.getRoutingCode(), e.getRail(), e.getCurrency(), e.getAmount(), e.getFee(),
                e.getClearingStatus(), e.getRemarks(), e.getCreatedAt(), e.getSettledAt()
        );
    }
}
