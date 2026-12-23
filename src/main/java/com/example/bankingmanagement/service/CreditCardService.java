package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.*;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.CreditCardRepository;
import com.example.bankingmanagement.repository.CreditCardStatementRepository;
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
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CreditCardService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final CreditCardRepository cardRepository;
    private final CreditCardStatementRepository statementRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;
    private final NotificationService notificationService;

    @Transactional
    public CreditCardResponseDTO issueCard(CreditCardRequestDTO dto) {
        Account account = accountRepository.findByAccountNumber(dto.getLinkedAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getLinkedAccountNumber()));

        currentUserService.assertAccountAccess(account, Permission.MANAGE_CARDS);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE to issue a credit card.");
        }

        BigDecimal limit = dto.getCreditLimit().setScale(2, RoundingMode.HALF_UP);
        CreditCard card = new CreditCard();
        card.setCardNumber(generateCardNumber());
        card.setCardHolderName(account.getCustomer().getFullName().toUpperCase());
        card.setCustomer(account.getCustomer());
        card.setLinkedAccount(account);
        card.setCreditLimit(limit);
        card.setAvailableLimit(limit);
        card.setOutstandingBalance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        card.setRewardPoints(0L);
        card.setBillingDay(1);
        card.setExpiryDate(LocalDate.now().plusYears(4));
        card.setStatus(CardStatus.ACTIVE);
        card.setCreatedAt(LocalDateTime.now());

        return toDTO(cardRepository.save(card));
    }

    @Transactional
    public CreditCardResponseDTO spend(Long id, CreditCardSpendDTO dto) {
        CreditCard card = cardRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Credit card not found: " + id));
        currentUserService.assertCustomerAccess(card.getCustomer().getId(), Permission.MANAGE_CARDS);

        if (card.getStatus() != CardStatus.ACTIVE) {
            throw new InvalidAccountStateException("Credit card is blocked.");
        }

        BigDecimal amount = dto.getAmount().setScale(2, RoundingMode.HALF_UP);
        if (card.getAvailableLimit().compareTo(amount) < 0) {
            throw new InsufficientBalanceException("Credit limit exceeded. Available limit: " + card.getAvailableLimit());
        }

        card.setAvailableLimit(card.getAvailableLimit().subtract(amount));
        card.setOutstandingBalance(card.getOutstandingBalance().add(amount));
        long earnedPoints = amount.divide(new BigDecimal("100"), 0, RoundingMode.DOWN).longValue();
        card.setRewardPoints(card.getRewardPoints() + earnedPoints);

        CreditCard saved = cardRepository.save(card);
        notificationService.notifyCustomer(card.getCustomer(), "Credit Card Spend",
                "Charged INR " + amount + " at " + dto.getMerchant() + ". Earned " + earnedPoints + " reward pts.",
                NotificationType.DEBIT, "SMS");
        return toDTO(saved);
    }

    @Transactional
    public CreditCardStatementDTO generateStatement(Long id) {
        CreditCard card = cardRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Credit card not found: " + id));
        currentUserService.assertCustomerAccess(card.getCustomer().getId(), Permission.MANAGE_CARDS);

        BigDecimal totalDue = card.getOutstandingBalance().setScale(2, RoundingMode.HALF_UP);
        BigDecimal minDue = totalDue.compareTo(BigDecimal.ZERO) == 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : totalDue.multiply(new BigDecimal("0.05")).max(new BigDecimal("200.00")).min(totalDue).setScale(2, RoundingMode.HALF_UP);

        CreditCardStatement stmt = new CreditCardStatement();
        stmt.setStatementNumber("STMT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        stmt.setCreditCard(card);
        stmt.setStatementDate(LocalDate.now());
        stmt.setDueDate(LocalDate.now().plusDays(15));
        stmt.setTotalDue(totalDue);
        stmt.setMinimumDue(minDue);
        stmt.setPaid(totalDue.compareTo(BigDecimal.ZERO) == 0);
        stmt.setPaidAt(totalDue.compareTo(BigDecimal.ZERO) == 0 ? LocalDateTime.now() : null);

        return toStatementDTO(statementRepository.save(stmt));
    }

    @Transactional
    public CreditCardResponseDTO payBill(Long id, CreditCardPayDTO dto) {
        CreditCard card = cardRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Credit card not found: " + id));
        currentUserService.assertCustomerAccess(card.getCustomer().getId(), Permission.MANAGE_CARDS);

        if (card.getOutstandingBalance().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAccountStateException("No outstanding credit card balance due.");
        }

        BigDecimal payment = dto.getAmount().min(card.getOutstandingBalance()).setScale(2, RoundingMode.HALF_UP);
        Account account = accountRepository.findByAccountNumberForUpdate(card.getLinkedAccount().getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Linked account not found"));

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE.");
        }
        if (account.getBalance().compareTo(payment) < 0) {
            throw new InsufficientBalanceException("Insufficient balance in linked account for card payment.");
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal newBalance = account.getBalance().subtract(payment);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        card.setOutstandingBalance(card.getOutstandingBalance().subtract(payment));
        card.setAvailableLimit(card.getCreditLimit().subtract(card.getOutstandingBalance()));
        CreditCard saved = cardRepository.save(card);

        if (card.getOutstandingBalance().compareTo(BigDecimal.ZERO) == 0) {
            List<CreditCardStatement> openStmts = statementRepository.findByCreditCardIdAndPaidFalse(card.getId());
            openStmts.forEach(s -> {
                s.setPaid(true);
                s.setPaidAt(now);
            });
            statementRepository.saveAll(openStmts);
        }

        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(TransactionType.WITHDRAWAL);
        tx.setAmount(payment);
        tx.setBalanceAfter(newBalance);
        tx.setDescription("Credit card bill payment (**** " + card.getCardNumber().substring(12) + ")");
        tx.setSourceAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);

        return toDTO(saved);
    }

    public PagedResponseDTO<CreditCardResponseDTO> getCards(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        User user = currentUserService.getCurrentUserOrNull();
        Page<CreditCardResponseDTO> cardPage;
        if (user == null || currentUserService.isStaff(user)) {
            cardPage = cardRepository.findByCustomerHomeBranchIdInOrderByCreatedAtDesc(currentUserService.branchesFor(Permission.MANAGE_CARDS), pageable).map(this::toDTO);
        } else {
            cardPage = cardRepository.findByCustomerIdOrderByCreatedAtDesc(user.getCustomer().getId(), pageable).map(this::toDTO);
        }
        return PagedResponseDTO.from(cardPage);
    }

    public PagedResponseDTO<CreditCardStatementDTO> getStatements(Long cardId, int page, int size) {
        CreditCard card = cardRepository.findById(cardId)
                .orElseThrow(() -> new ResourceNotFoundException("Credit card not found: " + cardId));
        currentUserService.assertCustomerAccess(card.getCustomer().getId(), Permission.MANAGE_CARDS);
        return PagedResponseDTO.from(
                statementRepository.findByCreditCardIdOrderByStatementDateDesc(cardId, PageRequest.of(page, size))
                        .map(this::toStatementDTO)
        );
    }

    private String generateCardNumber() {
        String candidate;
        do {
            long tail = 100_000_000_000L + Math.abs(RANDOM.nextLong()) % 900_000_000_000L;
            candidate = "5241" + tail;
        } while (cardRepository.existsByCardNumber(candidate));
        return candidate;
    }

    private CreditCardResponseDTO toDTO(CreditCard c) {
        String masked = "**** **** **** " + c.getCardNumber().substring(c.getCardNumber().length() - 4);
        return new CreditCardResponseDTO(
                c.getId(), masked, c.getCardHolderName(), c.getLinkedAccount().getAccountNumber(),
                c.getCreditLimit(), c.getAvailableLimit(), c.getOutstandingBalance(),
                c.getRewardPoints(), c.getBillingDay(), c.getExpiryDate(), c.getStatus(), c.getCreatedAt()
        );
    }

    private CreditCardStatementDTO toStatementDTO(CreditCardStatement s) {
        return new CreditCardStatementDTO(
                s.getId(), s.getStatementNumber(), s.getStatementDate(), s.getDueDate(),
                s.getTotalDue(), s.getMinimumDue(), s.isLateFeeApplied(), s.isPaid(), s.getPaidAt()
        );
    }
}
