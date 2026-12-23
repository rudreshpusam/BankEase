package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.*;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.BillPaymentRepository;
import com.example.bankingmanagement.repository.StandingInstructionRepository;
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
public class BillAndStandingService {

    private final BillPaymentRepository billRepository;
    private final StandingInstructionRepository standingRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;
    private final NotificationService notificationService;
    private final HighValueGuard highValueGuard;

    @Transactional
    public BillPayResponseDTO payBill(BillPayRequestDTO dto) {
        Account account = accountRepository.findByAccountNumberForUpdate(dto.getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getAccountNumber()));

        currentUserService.assertAccountAccess(account, Permission.PROCESS_TRANSACTIONS);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Account must be ACTIVE to pay bills.");
        }

        BigDecimal amount = dto.getAmount().setScale(2, RoundingMode.HALF_UP);
        highValueGuard.check(amount, dto.getOtpCode());
        if (account.getBalance().compareTo(amount) < 0) {
            throw new InsufficientBalanceException("Insufficient balance for bill payment.");
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().subtract(amount);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        String receipt = "BILL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        BillPayment bill = new BillPayment();
        bill.setReceiptNumber(receipt);
        bill.setAccount(account);
        bill.setCustomer(account.getCustomer());
        bill.setCategory(dto.getCategory());
        bill.setBillerName(dto.getBillerName());
        bill.setConsumerNumber(dto.getConsumerNumber());
        bill.setAmount(amount);
        bill.setPaidAt(now);

        BillPayment saved = billRepository.save(bill);

        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(TransactionType.WITHDRAWAL);
        tx.setAmount(amount);
        tx.setBalanceAfter(newBalance);
        tx.setDescription(dto.getCategory() + " bill: " + dto.getBillerName() + " (" + receipt + ")");
        tx.setSourceAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);

        notificationService.notifyCustomer(account.getCustomer(), "Bill Payment Successful",
                "Paid INR " + amount + " to " + dto.getBillerName() + " (" + receipt + ").",
                NotificationType.DEBIT, "SMS");

        return toBillDTO(saved);
    }

    public PagedResponseDTO<BillPayResponseDTO> getBills(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        User user = currentUserService.getCurrentUserOrNull();
        Page<BillPayResponseDTO> billPage;
        if (user == null || currentUserService.isStaff(user)) {
            billPage = billRepository.findByCustomerHomeBranchIdInOrderByPaidAtDesc(currentUserService.branchesFor(Permission.PROCESS_TRANSACTIONS), pageable).map(this::toBillDTO);
        } else {
            billPage = billRepository.findByCustomerIdOrderByPaidAtDesc(user.getCustomer().getId(), pageable).map(this::toBillDTO);
        }
        return PagedResponseDTO.from(billPage);
    }

    @Transactional
    public StandingInstructionResponseDTO createStandingInstruction(StandingInstructionRequestDTO dto) {
        Account sourceAccount = accountRepository.findByAccountNumber(dto.getSourceAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Source account not found: " + dto.getSourceAccountNumber()));

        currentUserService.assertAccountAccess(sourceAccount, Permission.PROCESS_TRANSACTIONS);
        if (sourceAccount.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Source account must be ACTIVE.");
        }
        // A repeat payment of ₹50,000 or more is confirmed with a one-time code when it is set up.
        if (dto.getAmount() != null && dto.getAmount().compareTo(HighValueGuard.THRESHOLD) >= 0) {
            highValueGuard.check(dto.getAmount(), dto.getOtpCode());
        }
        if (dto.getSourceAccountNumber().equals(dto.getTargetAccountNumber())) {
            throw new IllegalArgumentException("Source and target accounts must differ.");
        }
        accountRepository.findByAccountNumber(dto.getTargetAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Target account not found: " + dto.getTargetAccountNumber()));

        String freq = dto.getFrequency().trim().toUpperCase();
        if (!freq.equals("DAILY") && !freq.equals("WEEKLY") && !freq.equals("MONTHLY")) {
            throw new IllegalArgumentException("Frequency must be DAILY, WEEKLY, or MONTHLY.");
        }

        StandingInstruction si = new StandingInstruction();
        si.setInstructionNumber("SI-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        si.setSourceAccount(sourceAccount);
        si.setTargetAccountNumber(dto.getTargetAccountNumber());
        si.setCustomer(sourceAccount.getCustomer());
        si.setAmount(dto.getAmount().setScale(2, RoundingMode.HALF_UP));
        si.setFrequency(freq);
        si.setNextRunDate(LocalDate.now());
        si.setActive(true);
        si.setExecutionsCount(0);
        si.setDescription(dto.getDescription());
        si.setCreatedAt(LocalDateTime.now());

        return toSiDTO(standingRepository.save(si));
    }

    @Transactional
    public StandingInstructionResponseDTO toggleStandingInstruction(Long id) {
        StandingInstruction si = standingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Standing instruction not found: " + id));
        currentUserService.assertAccountAccess(si.getSourceAccount(), Permission.PROCESS_TRANSACTIONS);
        si.setActive(!si.isActive());
        return toSiDTO(standingRepository.save(si));
    }

    public PagedResponseDTO<StandingInstructionResponseDTO> getStandingInstructions(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        User user = currentUserService.getCurrentUserOrNull();
        Page<StandingInstructionResponseDTO> siPage;
        if (user == null || currentUserService.isStaff(user)) {
            siPage = standingRepository.findByCustomerHomeBranchIdInOrderByCreatedAtDesc(currentUserService.branchesFor(Permission.PROCESS_TRANSACTIONS), pageable).map(this::toSiDTO);
        } else {
            siPage = standingRepository.findByCustomerIdOrderByCreatedAtDesc(user.getCustomer().getId(), pageable).map(this::toSiDTO);
        }
        return PagedResponseDTO.from(siPage);
    }

    private BillPayResponseDTO toBillDTO(BillPayment b) {
        return new BillPayResponseDTO(
                b.getId(), b.getReceiptNumber(), b.getAccount().getAccountNumber(),
                b.getCategory(), b.getBillerName(), b.getConsumerNumber(), b.getAmount(), b.getPaidAt()
        );
    }

    private StandingInstructionResponseDTO toSiDTO(StandingInstruction s) {
        return new StandingInstructionResponseDTO(
                s.getId(), s.getInstructionNumber(), s.getSourceAccount().getAccountNumber(),
                s.getTargetAccountNumber(), s.getAmount(), s.getFrequency(),
                s.getNextRunDate(), s.isActive(), s.getExecutionsCount(),
                s.getDescription(), s.getCreatedAt()
        );
    }
}
