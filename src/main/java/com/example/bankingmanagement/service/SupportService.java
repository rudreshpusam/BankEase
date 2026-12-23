package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.dto.SupportTicketRequestDTO;
import com.example.bankingmanagement.dto.SupportTicketResolveDTO;
import com.example.bankingmanagement.dto.SupportTicketResponseDTO;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.SupportTicketRepository;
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
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SupportService {

    private final SupportTicketRepository ticketRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;
    private final NotificationService notificationService;

    @Transactional
    public SupportTicketResponseDTO createTicket(SupportTicketRequestDTO dto) {
        User user = currentUserService.requireCurrentUser();
        if (user.getCustomer() == null) {
            throw new ResourceNotFoundException("Customer profile required to raise a support ticket.");
        }

        SupportTicket ticket = new SupportTicket();
        ticket.setTicketNumber("TKT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        ticket.setCustomer(user.getCustomer());
        ticket.setCategory(dto.getCategory());
        ticket.setReferenceNumber(dto.getReferenceNumber());
        ticket.setDisputedAmount(dto.getDisputedAmount() != null ? dto.getDisputedAmount().setScale(2, RoundingMode.HALF_UP) : null);
        ticket.setSubject(dto.getSubject());
        ticket.setDescription(dto.getDescription());
        ticket.setStatus(TicketStatus.OPEN);
        ticket.setCreatedAt(LocalDateTime.now());

        return toDTO(ticketRepository.save(ticket));
    }

    @Transactional
    public SupportTicketResponseDTO resolveTicket(String ticketNumber, SupportTicketResolveDTO dto) {
        currentUserService.assertPermission(Permission.MANAGE_SUPPORT);

        SupportTicket ticket = ticketRepository.findByTicketNumber(ticketNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Support ticket not found: " + ticketNumber));
        currentUserService.assertCustomerAccess(ticket.getCustomer().getId(), Permission.MANAGE_SUPPORT);

        if (ticket.getStatus() == TicketStatus.RESOLVED || ticket.getStatus() == TicketStatus.REJECTED) {
            throw new InvalidAccountStateException("Ticket is already closed with status: " + ticket.getStatus());
        }

        User staff = currentUserService.getCurrentUserOrNull();
        LocalDateTime now = LocalDateTime.now();
        ticket.setStatus(dto.getStatus());
        ticket.setResolutionNotes(dto.getResolutionNotes());
        ticket.setAssignedStaffEmail(staff != null ? staff.getEmail() : "SYSTEM");

        if (dto.getStatus() == TicketStatus.RESOLVED || dto.getStatus() == TicketStatus.REJECTED) {
            ticket.setResolvedAt(now);
        }

        if (dto.getStatus() == TicketStatus.RESOLVED && dto.getRefundAmount() != null
                && dto.getRefundAmount().compareTo(BigDecimal.ZERO) > 0) {
            List<Account> customerAccounts = accountRepository.findByCustomerId(ticket.getCustomer().getId());
            Account creditTarget = customerAccounts.stream()
                    .filter(a -> a.getStatus() == AccountStatus.ACTIVE)
                    .findFirst()
                    .orElseThrow(() -> new InvalidAccountStateException("No ACTIVE customer account available for refund."));

            Account locked = accountRepository.findByAccountNumberForUpdate(creditTarget.getAccountNumber())
                    .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
            BigDecimal refund = dto.getRefundAmount().setScale(2, RoundingMode.HALF_UP);
            BigDecimal newBalance = locked.getBalance().add(refund);
            locked.setBalance(newBalance);
            locked.setUpdatedAt(now);
            accountRepository.save(locked);

            Transaction tx = new Transaction();
            tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
            tx.setType(TransactionType.DEPOSIT);
            tx.setAmount(refund);
            tx.setBalanceAfter(newBalance);
            tx.setDescription("Dispute refund (" + ticketNumber + ")");
            tx.setTargetAccount(locked);
            tx.setStatus(TransactionStatus.SUCCESS);
            tx.setCreatedAt(now);
            transactionRepository.save(tx);
        }

        SupportTicket saved = ticketRepository.save(ticket);
        notificationService.notifyCustomer(ticket.getCustomer(), "Support Ticket Updated",
                "Ticket " + ticketNumber + " is now " + dto.getStatus(),
                NotificationType.SYSTEM, "EMAIL");

        return toDTO(saved);
    }

    public PagedResponseDTO<SupportTicketResponseDTO> getTickets(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        User user = currentUserService.getCurrentUserOrNull();
        Page<SupportTicketResponseDTO> ticketPage;
        if (user == null || currentUserService.isStaff(user)) {
            ticketPage = ticketRepository.findByCustomerHomeBranchIdInOrderByCreatedAtDesc(currentUserService.branchesFor(Permission.MANAGE_SUPPORT), pageable).map(this::toDTO);
        } else {
            ticketPage = ticketRepository.findByCustomerIdOrderByCreatedAtDesc(user.getCustomer().getId(), pageable).map(this::toDTO);
        }
        return PagedResponseDTO.from(ticketPage);
    }

    private SupportTicketResponseDTO toDTO(SupportTicket t) {
        return new SupportTicketResponseDTO(
                t.getId(), t.getTicketNumber(), t.getCustomer().getFullName(),
                t.getCategory(), t.getReferenceNumber(), t.getDisputedAmount(),
                t.getSubject(), t.getDescription(), t.getStatus(), t.getResolutionNotes(),
                t.getAssignedStaffEmail(), t.getCreatedAt(), t.getResolvedAt()
        );
    }
}
