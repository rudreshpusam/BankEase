package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.*;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.ChequeBookRepository;
import com.example.bankingmanagement.repository.ChequeLeafRepository;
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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ChequeService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final ChequeBookRepository bookRepository;
    private final ChequeLeafRepository leafRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;

    @Transactional
    public ChequeBookResponseDTO issueChequeBook(ChequeBookRequestDTO dto) {
        Account account = accountRepository.findByAccountNumber(dto.getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getAccountNumber()));

        currentUserService.assertAccountAccess(account, Permission.MANAGE_ACCOUNTS);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Account must be ACTIVE to issue a cheque book.");
        }

        long startLeaf = 100_000L + Math.abs(RANDOM.nextInt(800_000));
        long endLeaf = startLeaf + dto.getTotalLeaves() - 1;
        LocalDateTime now = LocalDateTime.now();

        ChequeBook book = new ChequeBook();
        book.setBookNumber("CHQ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        book.setAccount(account);
        book.setCustomer(account.getCustomer());
        book.setStartLeafNumber(startLeaf);
        book.setEndLeafNumber(endLeaf);
        book.setTotalLeaves(dto.getTotalLeaves());
        book.setIssuedAt(now);

        ChequeBook savedBook = bookRepository.save(book);
        List<ChequeLeaf> leaves = new ArrayList<>();
        for (long n = startLeaf; n <= endLeaf; n++) {
            ChequeLeaf leaf = new ChequeLeaf();
            leaf.setChequeBook(savedBook);
            leaf.setChequeNumber(String.valueOf(n));
            leaf.setStatus(ChequeStatus.UNUSED);
            leaf.setUpdatedAt(now);
            leaves.add(leaf);
        }
        leafRepository.saveAll(leaves);

        return toBookDTO(savedBook);
    }

    @Transactional(noRollbackFor = InsufficientBalanceException.class)
    public ChequeLeafResponseDTO clearCheque(ChequeClearRequestDTO dto) {
        ChequeLeaf leaf = leafRepository.findByChequeNumber(dto.getChequeNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Cheque not found: " + dto.getChequeNumber()));

        Account account = accountRepository.findByAccountNumberForUpdate(leaf.getChequeBook().getAccount().getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Linked account not found"));

        currentUserService.assertAccountAccess(account, Permission.PROCESS_TRANSACTIONS);

        if (leaf.getStatus() != ChequeStatus.UNUSED) {
            throw new InvalidAccountStateException("Cheque cannot be cleared; status is " + leaf.getStatus());
        }
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Account is not ACTIVE.");
        }

        BigDecimal amount = dto.getAmount().setScale(2, RoundingMode.HALF_UP);
        LocalDateTime now = LocalDateTime.now();

        if (account.getBalance().compareTo(amount) < 0) {
            leaf.setPayeeName(dto.getPayeeName());
            leaf.setAmount(amount);
            leaf.setStatus(ChequeStatus.BOUNCED);
            leaf.setUpdatedAt(now);
            leafRepository.save(leaf);
            throw new InsufficientBalanceException("Cheque bounced due to insufficient balance.");
        }

        BigDecimal newBalance = account.getBalance().subtract(amount);
        account.setBalance(newBalance);
        account.setUpdatedAt(now);
        accountRepository.save(account);

        leaf.setPayeeName(dto.getPayeeName());
        leaf.setAmount(amount);
        leaf.setStatus(ChequeStatus.CLEARED);
        leaf.setUpdatedAt(now);
        ChequeLeaf savedLeaf = leafRepository.save(leaf);

        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(TransactionType.WITHDRAWAL);
        tx.setAmount(amount);
        tx.setBalanceAfter(newBalance);
        tx.setDescription("Cheque #" + leaf.getChequeNumber() + " cleared for " + dto.getPayeeName());
        tx.setSourceAccount(account);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);

        return toLeafDTO(savedLeaf);
    }

    @Transactional
    public ChequeLeafResponseDTO stopCheque(String chequeNumber) {
        ChequeLeaf leaf = leafRepository.findByChequeNumber(chequeNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Cheque not found: " + chequeNumber));

        currentUserService.assertAccountAccess(leaf.getChequeBook().getAccount(), Permission.MANAGE_ACCOUNTS);
        if (leaf.getStatus() != ChequeStatus.UNUSED) {
            throw new InvalidAccountStateException("Only UNUSED cheques can be stopped.");
        }

        leaf.setStatus(ChequeStatus.STOPPED);
        leaf.setUpdatedAt(LocalDateTime.now());
        return toLeafDTO(leafRepository.save(leaf));
    }

    public PagedResponseDTO<ChequeBookResponseDTO> getChequeBooks(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        User user = currentUserService.getCurrentUserOrNull();
        Page<ChequeBookResponseDTO> bookPage;
        if (user == null || currentUserService.isStaff(user)) {
            bookPage = bookRepository.findByCustomerHomeBranchIdInOrderByIssuedAtDesc(currentUserService.branchesFor(Permission.MANAGE_ACCOUNTS), pageable).map(this::toBookDTO);
        } else {
            bookPage = bookRepository.findByCustomerIdOrderByIssuedAtDesc(user.getCustomer().getId(), pageable).map(this::toBookDTO);
        }
        return PagedResponseDTO.from(bookPage);
    }

    public List<ChequeLeafResponseDTO> getLeaves(Long bookId) {
        ChequeBook book = bookRepository.findById(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Cheque book not found: " + bookId));
        currentUserService.assertAccountAccess(book.getAccount(), Permission.MANAGE_ACCOUNTS);
        return leafRepository.findByChequeBookIdOrderByIdAsc(bookId).stream().map(this::toLeafDTO).toList();
    }

    private ChequeBookResponseDTO toBookDTO(ChequeBook b) {
        return new ChequeBookResponseDTO(
                b.getId(), b.getBookNumber(), b.getAccount().getAccountNumber(),
                b.getStartLeafNumber(), b.getEndLeafNumber(), b.getTotalLeaves(), b.getIssuedAt()
        );
    }

    private ChequeLeafResponseDTO toLeafDTO(ChequeLeaf l) {
        return new ChequeLeafResponseDTO(
                l.getId(), l.getChequeNumber(), l.getPayeeName(), l.getAmount(), l.getStatus(), l.getUpdatedAt()
        );
    }
}
