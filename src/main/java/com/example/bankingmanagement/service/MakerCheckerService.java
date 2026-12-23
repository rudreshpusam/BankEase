package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.ApprovalResponseDTO;
import com.example.bankingmanagement.dto.ApprovalReviewDTO;
import com.example.bankingmanagement.dto.MakerTransferRequestDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.exception.UnauthorizedActionException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.ApprovalRequestRepository;
import com.example.bankingmanagement.repository.LoanRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MakerCheckerService {

    private final ApprovalRequestRepository approvalRepository;
    private final LoanRepository loanRepository;
    private final AccountRepository accountRepository;
    private final TransactionService transactionService;
    private final LoanService loanService;
    private final CurrentUserService currentUserService;
    private final NotificationService notificationService;

    @Transactional
    public ApprovalResponseDTO submitHighValueTransfer(MakerTransferRequestDTO dto) {
        User maker = currentUserService.requireCurrentUser();
        currentUserService.assertPermission(Permission.PROCESS_TRANSACTIONS);
        // Only the account the money leaves has to be in the maker's branch. It can go to any branch.
        currentUserService.assertAccountAccess(findAccount(dto.getFromAccountNumber()), Permission.PROCESS_TRANSACTIONS);

        ApprovalRequest req = new ApprovalRequest();
        req.setRequestNumber("APR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        req.setActionType(ApprovalActionType.HIGH_VALUE_TRANSFER);
        req.setSourceAccountNumber(dto.getFromAccountNumber());
        req.setTargetAccountNumber(dto.getToAccountNumber());
        req.setAmount(dto.getAmount());
        req.setSummary(dto.getDescription() != null && !dto.getDescription().isBlank()
                ? dto.getDescription()
                : "High-value transfer from " + dto.getFromAccountNumber() + " to " + dto.getToAccountNumber());
        req.setMakerEmail(maker.getEmail());
        req.setStatus(ApprovalStatus.PENDING);
        req.setCreatedAt(LocalDateTime.now());

        return toDTO(approvalRepository.save(req));
    }

    @Transactional
    public ApprovalResponseDTO submitLoanApprovalRequest(String loanNumber) {
        User maker = currentUserService.requireCurrentUser();
        currentUserService.assertPermission(Permission.MANAGE_LOANS);

        Loan loan = loanRepository.findByLoanNumber(loanNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found: " + loanNumber));
        currentUserService.assertCustomerAccess(loan.getCustomer().getId(), Permission.MANAGE_LOANS);

        if (loan.getStatus() != LoanStatus.PENDING) {
            throw new InvalidAccountStateException("Only PENDING loans can be submitted for dual approval.");
        }

        ApprovalRequest req = new ApprovalRequest();
        req.setRequestNumber("APR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        req.setActionType(ApprovalActionType.HIGH_VALUE_LOAN);
        req.setReferenceId(loan.getLoanNumber());
        req.setTargetAccountNumber(loan.getLinkedAccount().getAccountNumber());
        req.setAmount(loan.getPrincipalAmount());
        req.setSummary("Disbursement approval for loan " + loan.getLoanNumber() + " (" + loan.getLoanType() + ")");
        req.setMakerEmail(maker.getEmail());
        req.setStatus(ApprovalStatus.PENDING);
        req.setCreatedAt(LocalDateTime.now());

        return toDTO(approvalRepository.save(req));
    }

    @Transactional
    public ApprovalResponseDTO reviewRequest(String requestNumber, ApprovalReviewDTO dto) {
        currentUserService.assertPermission(Permission.CHECKER);
        User checker = currentUserService.requireCurrentUser();

        ApprovalRequest req = approvalRepository.findByRequestNumber(requestNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Approval request not found: " + requestNumber));
        currentUserService.assertAccountAccess(
                findAccount(req.getSourceAccountNumber() != null ? req.getSourceAccountNumber() : req.getTargetAccountNumber()),
                Permission.CHECKER);

        if (req.getStatus() != ApprovalStatus.PENDING) {
            throw new InvalidAccountStateException("Approval request is already " + req.getStatus());
        }
        if (req.getMakerEmail().equalsIgnoreCase(checker.getEmail())) {
            throw new UnauthorizedActionException("Dual-control violation: Maker cannot approve or reject their own request.");
        }

        if (Boolean.TRUE.equals(dto.getApprove())) {
            if (req.getActionType() == ApprovalActionType.HIGH_VALUE_LOAN) {
                // Disbursing a loan is a lending decision: the checker needs the loans permission too.
                if (!currentUserService.hasPermission(checker, Permission.MANAGE_LOANS)) {
                    throw new UnauthorizedActionException(
                            "Approving a loan needs the Loans permission. Ask the Branch Manager to approve it.");
                }
            }
            currentUserService.assertWithinApprovalLimit(
                    req.getActionType() == ApprovalActionType.HIGH_VALUE_LOAN
                            ? CurrentUserService.ApprovalKind.LOAN
                            : CurrentUserService.ApprovalKind.CHECKER,
                    req.getAmount());
        }

        LocalDateTime now = LocalDateTime.now();
        req.setCheckerEmail(checker.getEmail());
        req.setRemarks(dto.getRemarks());
        req.setReviewedAt(now);

        if (!Boolean.TRUE.equals(dto.getApprove())) {
            req.setStatus(ApprovalStatus.REJECTED);
            return toDTO(approvalRepository.save(req));
        }

        if (req.getActionType() == ApprovalActionType.HIGH_VALUE_TRANSFER) {
            transactionService.executeApprovedSystemTransfer(
                    req.getSourceAccountNumber(),
                    req.getTargetAccountNumber(),
                    req.getAmount(),
                    "Dual-approved transfer (" + req.getRequestNumber() + "): " + req.getSummary()
            );
        } else if (req.getActionType() == ApprovalActionType.HIGH_VALUE_LOAN) {
            loanService.executeSystemLoanDisbursement(req.getReferenceId(), checker.getEmail());
        }

        req.setStatus(ApprovalStatus.APPROVED);
        ApprovalResponseDTO saved = toDTO(approvalRepository.save(req));
        notificationService.notifyUser(checker, "Approval Executed",
                "Approved " + req.getRequestNumber() + " (" + req.getActionType() + ")",
                NotificationType.APPROVAL, "IN_APP");
        return saved;
    }

    public PagedResponseDTO<ApprovalResponseDTO> getApprovals(int page, int size) {
        User user = currentUserService.requireCurrentUser();
        if (!currentUserService.isEmployee(user)) {
            throw new UnauthorizedActionException("Only bank employees can view the maker-checker queue.");
        }
        return PagedResponseDTO.from(
                approvalRepository.findInBranches(currentUserService.requireOwnBranches(), PageRequest.of(page, size)).map(this::toDTO)
        );
    }

    private Account findAccount(String accountNumber) {
        return accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountNumber));
    }

    private ApprovalResponseDTO toDTO(ApprovalRequest r) {
        return new ApprovalResponseDTO(
                r.getId(), r.getRequestNumber(), r.getActionType(),
                r.getSourceAccountNumber(), r.getTargetAccountNumber(), r.getReferenceId(),
                r.getAmount(), r.getSummary(), r.getMakerEmail(), r.getCheckerEmail(),
                r.getStatus(), r.getRemarks(), r.getCreatedAt(), r.getReviewedAt()
        );
    }
}
