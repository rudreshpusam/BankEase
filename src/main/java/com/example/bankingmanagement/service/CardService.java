package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.DebitCardRequestDTO;
import com.example.bankingmanagement.dto.DebitCardResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.DebitCardRepository;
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
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class CardService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final DebitCardRepository cardRepository;
    private final AccountRepository accountRepository;
    private final CurrentUserService currentUserService;

    @Transactional
    public DebitCardResponseDTO issueCard(DebitCardRequestDTO dto) {
        Account account = accountRepository.findByAccountNumber(dto.getLinkedAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getLinkedAccountNumber()));

        currentUserService.assertCustomerAccess(account.getCustomer().getId(), Permission.MANAGE_CARDS);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Linked account must be ACTIVE to issue a debit card.");
        }

        DebitCard card = new DebitCard();
        card.setCardNumber(generateCardNumber());
        card.setCardHolderName(account.getCustomer().getFullName().toUpperCase());
        card.setCustomer(account.getCustomer());
        card.setLinkedAccount(account);
        card.setExpiryDate(LocalDate.now().plusYears(5));
        card.setDailyLimit(dto.getDailyLimit().setScale(2, RoundingMode.HALF_UP));
        card.setStatus(CardStatus.ACTIVE);
        card.setCreatedAt(LocalDateTime.now());

        return toResponseDTO(cardRepository.save(card));
    }

    public PagedResponseDTO<DebitCardResponseDTO> getCards(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        User user = currentUserService.getCurrentUserOrNull();

        Page<DebitCardResponseDTO> cardPage;
        if (user == null || currentUserService.isStaff(user)) {
            cardPage = cardRepository.findByCustomerHomeBranchIdIn(currentUserService.branchesFor(Permission.MANAGE_CARDS), pageable).map(this::toResponseDTO);
        } else {
            if (user.getCustomer() == null) {
                throw new ResourceNotFoundException("No customer profile linked to this user.");
            }
            cardPage = cardRepository.findByCustomerId(user.getCustomer().getId(), pageable).map(this::toResponseDTO);
        }
        return PagedResponseDTO.from(cardPage);
    }

    @Transactional
    public DebitCardResponseDTO updateStatus(Long id, CardStatus status) {
        DebitCard card = cardRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Card not found with id: " + id));
        currentUserService.assertCustomerAccess(card.getCustomer().getId(), Permission.MANAGE_CARDS);
        card.setStatus(status);
        return toResponseDTO(cardRepository.save(card));
    }

    @Transactional
    public DebitCardResponseDTO updateLimit(Long id, BigDecimal dailyLimit) {
        DebitCard card = cardRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Card not found with id: " + id));
        currentUserService.assertCustomerAccess(card.getCustomer().getId(), Permission.MANAGE_CARDS);
        card.setDailyLimit(dailyLimit.setScale(2, RoundingMode.HALF_UP));
        return toResponseDTO(cardRepository.save(card));
    }

    private String generateCardNumber() {
        String candidate;
        do {
            long tail = 100_000_000_000L + Math.abs(RANDOM.nextLong()) % 900_000_000_000L;
            candidate = "4532" + tail;
        } while (cardRepository.existsByCardNumber(candidate));
        return candidate;
    }

    private DebitCardResponseDTO toResponseDTO(DebitCard card) {
        String num = card.getCardNumber();
        String masked = "**** **** **** " + num.substring(num.length() - 4);
        return new DebitCardResponseDTO(
                card.getId(),
                masked,
                card.getCardHolderName(),
                card.getCustomer().getId(),
                card.getLinkedAccount().getAccountNumber(),
                card.getExpiryDate(),
                card.getDailyLimit(),
                card.getStatus(),
                card.getCreatedAt()
        );
    }
}
