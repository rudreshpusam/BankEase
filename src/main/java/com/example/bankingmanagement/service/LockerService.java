package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.LockerAllocateRequestDTO;
import com.example.bankingmanagement.dto.LockerResponseDTO;
import com.example.bankingmanagement.dto.LockerReviewDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.LockerAccessLogRepository;
import com.example.bankingmanagement.repository.LockerRepository;
import com.example.bankingmanagement.repository.TransactionRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LockerService {

    private final LockerRepository lockerRepository;
    private final LockerAccessLogRepository accessLogRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;
    private final NotificationService notificationService;

    @Transactional
    public LockerResponseDTO allocateLocker(LockerAllocateRequestDTO dto) {
        Account account = accountRepository.findByAccountNumberForUpdate(dto.getLinkedAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getLinkedAccountNumber()));

        currentUserService.assertAccountAccess(account, Permission.MANAGE_ACCOUNTS);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE.");
        }

        BigDecimal rent = rentForSize(dto.getSize());
        if (account.getBalance().compareTo(rent) < 0) {
            throw new InsufficientBalanceException("Insufficient balance for locker annual rent (" + rent + ").");
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().subtract(rent);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        String lockerNum = "LKR-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Locker locker = new Locker();
        locker.setLockerNumber(lockerNum);
        locker.setCustomer(account.getCustomer());
        locker.setLinkedAccount(account);
        locker.setSize(dto.getSize());
        locker.setAnnualRent(rent);
        locker.setStatus(LockerStatus.OCCUPIED);
        locker.setAllocatedDate(LocalDate.now());
        locker.setNextRentDueDate(LocalDate.now().plusYears(1));
        locker.setCreatedAt(now);

        Locker saved = lockerRepository.save(locker);

        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(TransactionType.WITHDRAWAL);
        tx.setAmount(rent);
        tx.setBalanceAfter(newBalance);
        tx.setDescription("Safe deposit locker rent (" + lockerNum + " - " + dto.getSize() + ")");
        tx.setSourceAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);

        return toDTO(saved);
    }

    @Transactional
    public Map<String, Object> recordAccess(String lockerNumber, String remarks) {
        Locker locker = lockerRepository.findByLockerNumber(lockerNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Locker not found: " + lockerNumber));
        currentUserService.assertCustomerAccess(locker.getCustomer().getId(), Permission.MANAGE_ACCOUNTS);

        // Visits go on while a surrender request waits: the customer still has to empty the locker.
        if (locker.getStatus() == LockerStatus.SURRENDERED) {
            throw new InvalidAccountStateException("Locker is surrendered.");
        }

        User user = currentUserService.getCurrentUserOrNull();
        LockerAccessLog logEntry = new LockerAccessLog();
        logEntry.setLocker(locker);
        logEntry.setAccessedBy(user != null ? user.getEmail() : locker.getCustomer().getEmail());
        logEntry.setRemarks(remarks != null && !remarks.isBlank() ? remarks : "Routine vault visit");
        logEntry.setAccessedAt(LocalDateTime.now());
        LockerAccessLog saved = accessLogRepository.save(logEntry);

        return Map.of(
                "lockerNumber", lockerNumber,
                "accessedBy", saved.getAccessedBy(),
                "remarks", saved.getRemarks(),
                "accessedAt", saved.getAccessedAt()
        );
    }

    public List<Map<String, Object>> getAccessLogs(String lockerNumber) {
        Locker locker = lockerRepository.findByLockerNumber(lockerNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Locker not found: " + lockerNumber));
        currentUserService.assertCustomerAccess(locker.getCustomer().getId(), Permission.MANAGE_ACCOUNTS);

        return accessLogRepository.findByLockerIdOrderByAccessedAtDesc(locker.getId()).stream()
                .map(l -> Map.<String, Object>of(
                        "id", l.getId(),
                        "accessedBy", l.getAccessedBy(),
                        "remarks", l.getRemarks(),
                        "accessedAt", l.getAccessedAt()
                )).toList();
    }

    /** Staff surrender a locker at once. A customer only asks; the locker stays theirs until an employee approves. */
    @Transactional
    public LockerResponseDTO surrenderLocker(String lockerNumber) {
        Locker locker = findForUpdate(lockerNumber);
        currentUserService.assertCustomerAccess(locker.getCustomer().getId(), Permission.MANAGE_ACCOUNTS);
        User actor = currentUserService.requireCurrentUser();

        if (locker.getStatus() == LockerStatus.SURRENDERED) {
            throw new InvalidAccountStateException("Locker is already surrendered.");
        }
        if (locker.getStatus() == LockerStatus.SURRENDER_PENDING) {
            throw new InvalidAccountStateException(currentUserService.isStaff(actor)
                    ? "The customer already asked to surrender this locker. Approve or reject the request instead."
                    : "You already asked to surrender this locker. A bank employee will check the request.");
        }

        LocalDateTime now = LocalDateTime.now();
        locker.setSurrenderRemarks(null);
        if (currentUserService.isStaff(actor)) {
            // The employee checks the locker with the customer at the counter, so this is also the approval.
            locker.setStatus(LockerStatus.SURRENDERED);
            locker.setSurrenderReviewedBy(actor.getEmail());
            locker.setSurrenderReviewedAt(now);
            return toDTO(lockerRepository.save(locker));
        }

        locker.setStatus(LockerStatus.SURRENDER_PENDING);
        locker.setSurrenderRequestedAt(now);
        locker.setSurrenderReviewedBy(null);
        locker.setSurrenderReviewedAt(null);
        Locker saved = lockerRepository.save(locker);
        notificationService.notifyCustomer(locker.getCustomer(), "Locker surrender requested",
                "We received your request to surrender locker " + lockerNumber
                        + ". It stays yours until a bank employee approves the request.",
                NotificationType.APPROVAL, "IN_APP");
        return toDTO(saved);
    }

    public PagedResponseDTO<LockerResponseDTO> getSurrenderRequests(int page, int size) {
        return PagedResponseDTO.from(lockerRepository
                .findByStatusAndCustomerHomeBranchIdInOrderBySurrenderRequestedAtAsc(LockerStatus.SURRENDER_PENDING,
                        currentUserService.branchesFor(Permission.MANAGE_ACCOUNTS), PageRequest.of(page, size))
                .map(this::toDTO));
    }

    /** Approves or rejects a customer's surrender request. After a rejection the customer keeps the locker. */
    @Transactional
    public LockerResponseDTO reviewSurrender(String lockerNumber, LockerReviewDTO dto) {
        currentUserService.assertPermission(Permission.MANAGE_ACCOUNTS);
        User reviewer = currentUserService.requireCurrentUser();

        // Locked, so two employees deciding at the same moment can't both go through.
        Locker locker = findForUpdate(lockerNumber);
        currentUserService.assertCustomerAccess(locker.getCustomer().getId(), Permission.MANAGE_ACCOUNTS);
        if (locker.getStatus() != LockerStatus.SURRENDER_PENDING) {
            throw new InvalidAccountStateException("This locker has no surrender request waiting for approval.");
        }

        boolean approve = Boolean.TRUE.equals(dto.getApprove());
        String remarks = dto.getRemarks() == null || dto.getRemarks().isBlank() ? null : dto.getRemarks().trim();
        if (!approve && remarks == null) {
            throw new IllegalArgumentException("Give a reason for rejecting, so the customer knows what to do.");
        }

        locker.setStatus(approve ? LockerStatus.SURRENDERED : LockerStatus.OCCUPIED);
        locker.setSurrenderReviewedBy(reviewer.getEmail());
        locker.setSurrenderReviewedAt(LocalDateTime.now());
        locker.setSurrenderRemarks(remarks);
        Locker saved = lockerRepository.save(locker);

        notificationService.notifyCustomer(locker.getCustomer(),
                approve ? "Locker surrendered" : "Locker surrender rejected",
                approve ? "Your request was approved. Locker " + lockerNumber + " is now surrendered."
                        : "Your request to surrender locker " + lockerNumber
                                + " was not approved, so the locker is still yours. Reason: " + remarks,
                NotificationType.APPROVAL, "IN_APP");
        return toDTO(saved);
    }

    private Locker findForUpdate(String lockerNumber) {
        return lockerRepository.findByLockerNumberForUpdate(lockerNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Locker not found: " + lockerNumber));
    }

    public PagedResponseDTO<LockerResponseDTO> getLockers(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        User user = currentUserService.getCurrentUserOrNull();
        Page<LockerResponseDTO> lockerPage;
        if (user == null || currentUserService.isStaff(user)) {
            lockerPage = lockerRepository.findByCustomerHomeBranchIdInOrderByCreatedAtDesc(currentUserService.branchesFor(Permission.MANAGE_ACCOUNTS), pageable).map(this::toDTO);
        } else {
            lockerPage = lockerRepository.findByCustomerIdOrderByCreatedAtDesc(user.getCustomer().getId(), pageable).map(this::toDTO);
        }
        return PagedResponseDTO.from(lockerPage);
    }

    private BigDecimal rentForSize(LockerSize size) {
        return switch (size) {
            case SMALL -> new BigDecimal("1500.00");
            case MEDIUM -> new BigDecimal("3000.00");
            case LARGE -> new BigDecimal("5000.00");
        };
    }

    private LockerResponseDTO toDTO(Locker l) {
        return new LockerResponseDTO(
                l.getId(), l.getLockerNumber(), l.getCustomer().getFullName(),
                l.getLinkedAccount().getAccountNumber(), l.getSize(), l.getAnnualRent(),
                l.getStatus(), l.getAllocatedDate(), l.getNextRentDueDate(), l.getCreatedAt(),
                l.getSurrenderRequestedAt(), l.getSurrenderReviewedBy(), l.getSurrenderReviewedAt(), l.getSurrenderRemarks()
        );
    }
}
