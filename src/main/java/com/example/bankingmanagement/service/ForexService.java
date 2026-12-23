package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.ForexConvertRequestDTO;
import com.example.bankingmanagement.dto.ForexWalletResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.exception.InsufficientBalanceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.ForexWalletRepository;
import com.example.bankingmanagement.repository.TransactionRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ForexService {

    private static final Map<String, BigDecimal> INR_PER_UNIT_RATES = Map.of(
            "USD", new BigDecimal("84.50"),
            "EUR", new BigDecimal("91.20"),
            "GBP", new BigDecimal("107.00"),
            "AED", new BigDecimal("23.00"),
            "SGD", new BigDecimal("63.10"),
            "JPY", new BigDecimal("0.56")
    );

    private final ForexWalletRepository walletRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;

    @Cacheable("forexRates")
    public Map<String, BigDecimal> getRates() {
        return INR_PER_UNIT_RATES;
    }

    @Transactional
    public ForexWalletResponseDTO buyForeignCurrency(ForexConvertRequestDTO dto) {
        String currency = dto.getCurrency().trim().toUpperCase();
        BigDecimal rate = INR_PER_UNIT_RATES.get(currency);
        if (rate == null) {
            throw new IllegalArgumentException("Unsupported currency: " + currency + ". Supported: " + INR_PER_UNIT_RATES.keySet());
        }

        Account inrAccount = accountRepository.findByAccountNumberForUpdate(dto.getLinkedInrAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getLinkedInrAccountNumber()));

        currentUserService.assertAccountAccess(inrAccount, Permission.PROCESS_TRANSACTIONS);
        if (inrAccount.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked INR account must be ACTIVE.");
        }

        BigDecimal inrAmount = dto.getAmount().setScale(2, RoundingMode.HALF_UP);
        if (inrAccount.getBalance().compareTo(inrAmount) < 0) {
            throw new InsufficientBalanceException("Insufficient INR balance for forex purchase.");
        }

        BigDecimal foreignCredited = inrAmount.divide(rate, 2, RoundingMode.HALF_UP);
        LocalDateTime now = LocalDateTime.now();

        BigDecimal newInrBal = inrAccount.getBalance().subtract(inrAmount);
        inrAccount.setBalance(newInrBal);
        inrAccount.setUpdatedAt(now);
        accountRepository.save(inrAccount);

        ForexWallet wallet = walletRepository.findByCustomerIdAndCurrency(inrAccount.getCustomer().getId(), currency)
                .orElseGet(() -> {
                    ForexWallet w = new ForexWallet();
                    w.setWalletNumber("FX-" + currency + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
                    w.setCustomer(inrAccount.getCustomer());
                    w.setLinkedInrAccount(inrAccount);
                    w.setCurrency(currency);
                    w.setBalance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                    w.setCreatedAt(now);
                    return w;
                });

        wallet.setBalance(wallet.getBalance().add(foreignCredited));
        wallet.setUpdatedAt(now);
        ForexWallet saved = walletRepository.save(wallet);

        recordTx(TransactionType.WITHDRAWAL, inrAmount, newInrBal,
                "Forex buy " + foreignCredited + " " + currency + " @ " + rate, inrAccount, null, now);

        return toDTO(saved);
    }

    @Transactional
    public ForexWalletResponseDTO sellForeignCurrency(ForexConvertRequestDTO dto) {
        String currency = dto.getCurrency().trim().toUpperCase();
        BigDecimal rate = INR_PER_UNIT_RATES.get(currency);
        if (rate == null) {
            throw new IllegalArgumentException("Unsupported currency: " + currency);
        }

        Account inrAccount = accountRepository.findByAccountNumberForUpdate(dto.getLinkedInrAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getLinkedInrAccountNumber()));

        currentUserService.assertAccountAccess(inrAccount, Permission.PROCESS_TRANSACTIONS);
        if (inrAccount.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked INR account must be ACTIVE.");
        }

        ForexWallet wallet = walletRepository.findByCustomerIdAndCurrency(inrAccount.getCustomer().getId(), currency)
                .orElseThrow(() -> new ResourceNotFoundException("No " + currency + " forex wallet found."));

        BigDecimal foreignAmount = dto.getAmount().setScale(2, RoundingMode.HALF_UP);
        if (wallet.getBalance().compareTo(foreignAmount) < 0) {
            throw new InsufficientBalanceException("Insufficient " + currency + " balance in forex wallet.");
        }

        BigDecimal inrProceeds = foreignAmount.multiply(rate).setScale(2, RoundingMode.HALF_UP);
        LocalDateTime now = LocalDateTime.now();

        wallet.setBalance(wallet.getBalance().subtract(foreignAmount));
        wallet.setUpdatedAt(now);
        ForexWallet saved = walletRepository.save(wallet);

        BigDecimal newInrBal = inrAccount.getBalance().add(inrProceeds);
        inrAccount.setBalance(newInrBal);
        inrAccount.setUpdatedAt(now);
        accountRepository.save(inrAccount);

        recordTx(TransactionType.DEPOSIT, inrProceeds, newInrBal,
                "Forex sell " + foreignAmount + " " + currency + " @ " + rate, null, inrAccount, now);

        return toDTO(saved);
    }

    public PagedResponseDTO<ForexWalletResponseDTO> getWallets(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        User user = currentUserService.getCurrentUserOrNull();
        Page<ForexWalletResponseDTO> walletPage;
        if (user == null || currentUserService.isStaff(user)) {
            walletPage = walletRepository.findByCustomerHomeBranchIdInOrderByCreatedAtDesc(currentUserService.branchesFor(Permission.PROCESS_TRANSACTIONS), pageable).map(this::toDTO);
        } else {
            walletPage = walletRepository.findByCustomerIdOrderByCreatedAtDesc(user.getCustomer().getId(), pageable).map(this::toDTO);
        }
        return PagedResponseDTO.from(walletPage);
    }

    private void recordTx(TransactionType type, BigDecimal amount, BigDecimal balanceAfter,
                          String desc, Account src, Account dst, LocalDateTime now) {
        Transaction tx = new Transaction();
        tx.setReferenceNumber("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        tx.setType(type);
        tx.setAmount(amount);
        tx.setBalanceAfter(balanceAfter);
        tx.setDescription(desc);
        tx.setSourceAccount(src);
        tx.setTargetAccount(dst);
        tx.setStatus(TransactionStatus.SUCCESS);
        tx.setCreatedAt(now);
        transactionRepository.save(tx);
    }

    private ForexWalletResponseDTO toDTO(ForexWallet w) {
        return new ForexWalletResponseDTO(
                w.getId(), w.getWalletNumber(), w.getCustomer().getFullName(),
                w.getLinkedInrAccount().getAccountNumber(), w.getCurrency(), w.getBalance(), w.getUpdatedAt()
        );
    }
}
