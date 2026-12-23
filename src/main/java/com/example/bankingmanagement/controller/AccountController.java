package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.AccountApplicationDTO;
import com.example.bankingmanagement.dto.AccountRequestDTO;
import com.example.bankingmanagement.dto.AccountResponseDTO;
import com.example.bankingmanagement.dto.AccountReviewDTO;
import com.example.bankingmanagement.dto.AccountStatusUpdateDTO;
import com.example.bankingmanagement.dto.JointHolderRequestDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.service.AccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/accounts")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Accounts", description = "Bank account creation, balance lookup, and lifecycle status management")
public class AccountController {

    private final AccountService accountService;

    @PostMapping
    @Operation(summary = "Open a bank account (SAVINGS or CURRENT). Active at once for staff; a customer's stays PENDING until an employee approves it")
    public ResponseEntity<AccountResponseDTO> createAccount(@Valid @RequestBody AccountRequestDTO request) {
        return new ResponseEntity<>(accountService.createAccount(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "List paginated bank accounts (Admin sees all; Customer sees own accounts)")
    public ResponseEntity<PagedResponseDTO<AccountResponseDTO>> getAllAccounts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir
    ) {
        return ResponseEntity.ok(accountService.getAllAccounts(page, size, sortBy, sortDir));
    }

    @GetMapping("/customer/{customerId}")
    @Operation(summary = "Get paginated bank accounts for a specific customer")
    public ResponseEntity<PagedResponseDTO<AccountResponseDTO>> getAccountsByCustomer(
            @PathVariable Long customerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(accountService.getAccountsByCustomer(customerId, page, size));
    }

    @GetMapping("/pending")
    @Operation(summary = "List accounts waiting for approval, oldest first (MANAGE_ACCOUNTS)")
    public ResponseEntity<PagedResponseDTO<AccountApplicationDTO>> getPendingAccounts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(accountService.getPendingAccounts(page, size));
    }

    @PatchMapping("/{accountNumber}/review")
    @Operation(summary = "Approve or reject a pending account (MANAGE_ACCOUNTS)")
    public ResponseEntity<AccountResponseDTO> reviewAccount(
            @PathVariable String accountNumber,
            @Valid @RequestBody AccountReviewDTO request
    ) {
        return ResponseEntity.ok(accountService.reviewAccount(accountNumber, request));
    }

    @GetMapping("/{accountNumber}")
    @Operation(summary = "Get account details and balance by account number")
    public ResponseEntity<AccountResponseDTO> getAccountByNumber(@PathVariable String accountNumber) {
        return ResponseEntity.ok(accountService.getAccountByNumber(accountNumber));
    }

    @PatchMapping("/{accountNumber}/status")
    @Operation(summary = "Freeze, activate, or close a bank account (Admin or MANAGE_ACCOUNTS)")
    public ResponseEntity<AccountResponseDTO> updateAccountStatus(
            @PathVariable String accountNumber,
            @Valid @RequestBody AccountStatusUpdateDTO request
    ) {
        return ResponseEntity.ok(accountService.updateAccountStatus(accountNumber, request.getStatus()));
    }

    @PostMapping("/{accountNumber}/joint-holders")
    @Operation(summary = "Add a joint account holder (secondary customer) to an account")
    public ResponseEntity<AccountResponseDTO> addJointHolder(
            @PathVariable String accountNumber,
            @Valid @RequestBody JointHolderRequestDTO request
    ) {
        return ResponseEntity.ok(accountService.addJointHolder(accountNumber, request.getCustomerId()));
    }
}
