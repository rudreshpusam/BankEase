package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.dto.TransactionResponseDTO;
import com.example.bankingmanagement.dto.UpiPayRequestDTO;
import com.example.bankingmanagement.dto.UpiRegisterRequestDTO;
import com.example.bankingmanagement.dto.UpiResponseDTO;
import com.example.bankingmanagement.exception.DuplicateResourceException;
import com.example.bankingmanagement.exception.InvalidAccountStateException;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.model.*;
import com.example.bankingmanagement.repository.AccountRepository;
import com.example.bankingmanagement.repository.UpiProfileRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class UpiService {

    private final UpiProfileRepository upiRepository;
    private final AccountRepository accountRepository;
    private final TransactionService transactionService;
    private final CurrentUserService currentUserService;
    private final HighValueGuard highValueGuard;

    @Transactional
    public UpiResponseDTO registerVpa(UpiRegisterRequestDTO dto) {
        Account account = accountRepository.findByAccountNumber(dto.getAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + dto.getAccountNumber()));

        currentUserService.assertAccountAccess(account, Permission.PROCESS_TRANSACTIONS);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException("Account must be ACTIVE to register a UPI ID.");
        }

        String vpa = dto.getHandle().trim().toLowerCase() + "@novabank";
        if (upiRepository.existsByVpa(vpa)) {
            throw new DuplicateResourceException("UPI ID already exists: " + vpa);
        }

        String encodedName = URLEncoder.encode(account.getCustomer().getFullName(), StandardCharsets.UTF_8);
        String qrPayload = "upi://pay?pa=" + vpa + "&pn=" + encodedName + "&cu=INR";

        UpiProfile profile = new UpiProfile();
        profile.setVpa(vpa);
        profile.setAccount(account);
        profile.setCustomer(account.getCustomer());
        profile.setQrPayload(qrPayload);
        profile.setActive(true);
        profile.setCreatedAt(LocalDateTime.now());

        return toDTO(upiRepository.save(profile));
    }

    public UpiResponseDTO resolveVpa(String vpa) {
        UpiProfile profile = upiRepository.findByVpa(vpa.trim().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("UPI ID not found: " + vpa));
        return toDTO(profile);
    }

    @Transactional
    public TransactionResponseDTO payByUpi(UpiPayRequestDTO dto) {
        Account sourceAccount = accountRepository.findByAccountNumber(dto.getFromAccountNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Source account not found: " + dto.getFromAccountNumber()));

        currentUserService.assertAccountAccess(sourceAccount, Permission.PROCESS_TRANSACTIONS);

        UpiProfile receiver = upiRepository.findByVpa(dto.getToVpa().trim().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("Receiver UPI ID not found: " + dto.getToVpa()));

        if (!receiver.isActive()) {
            throw new InvalidAccountStateException("Receiver UPI ID is inactive.");
        }

        highValueGuard.check(dto.getAmount(), dto.getOtpCode());
        String desc = "UPI to " + receiver.getVpa()
                + (dto.getNote() != null && !dto.getNote().isBlank() ? " (" + dto.getNote() + ")" : "");
        return transactionService.executeApprovedSystemTransfer(
                sourceAccount.getAccountNumber(),
                receiver.getAccount().getAccountNumber(),
                dto.getAmount(),
                desc
        );
    }

    public PagedResponseDTO<UpiResponseDTO> getUpiProfiles(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        User user = currentUserService.getCurrentUserOrNull();

        Page<UpiResponseDTO> upiPage;
        if (user == null || currentUserService.isStaff(user)) {
            upiPage = upiRepository.findByCustomerHomeBranchIdIn(currentUserService.branchesFor(Permission.PROCESS_TRANSACTIONS), pageable).map(this::toDTO);
        } else {
            if (user.getCustomer() == null) {
                throw new ResourceNotFoundException("No customer profile linked to this user.");
            }
            upiPage = upiRepository.findByCustomerId(user.getCustomer().getId(), pageable).map(this::toDTO);
        }
        return PagedResponseDTO.from(upiPage);
    }

    private UpiResponseDTO toDTO(UpiProfile p) {
        return new UpiResponseDTO(
                p.getId(), p.getVpa(), p.getAccount().getAccountNumber(),
                p.getCustomer().getFullName(), p.getQrPayload(), p.isActive(), p.getCreatedAt()
        );
    }
}
