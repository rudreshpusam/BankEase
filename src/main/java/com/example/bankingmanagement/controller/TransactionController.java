package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.DepositWithdrawRequestDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.dto.TransactionResponseDTO;
import com.example.bankingmanagement.dto.TransferRequestDTO;
import com.example.bankingmanagement.service.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/transactions")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Transactions", description = "Deposit, withdraw, fund transfer, and paginated ledger history")
public class TransactionController {

    private final TransactionService transactionService;

    @PostMapping("/deposit")
    @Operation(summary = "Deposit funds into an active bank account")
    public ResponseEntity<TransactionResponseDTO> deposit(@Valid @RequestBody DepositWithdrawRequestDTO request) {
        return new ResponseEntity<>(transactionService.deposit(request), HttpStatus.CREATED);
    }

    @PostMapping("/withdraw")
    @Operation(summary = "Withdraw funds from an active bank account")
    public ResponseEntity<TransactionResponseDTO> withdraw(@Valid @RequestBody DepositWithdrawRequestDTO request) {
        return new ResponseEntity<>(transactionService.withdraw(request), HttpStatus.CREATED);
    }

    @PostMapping("/transfer")
    @Operation(summary = "Transfer funds atomically between two active bank accounts")
    public ResponseEntity<TransactionResponseDTO> transfer(@Valid @RequestBody TransferRequestDTO request) {
        return new ResponseEntity<>(transactionService.transfer(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Get paginated transaction history (Admin sees all; Customer sees own)")
    public ResponseEntity<PagedResponseDTO<TransactionResponseDTO>> getTransactions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(transactionService.getTransactions(page, size));
    }

    @GetMapping("/account/{accountNumber}")
    @Operation(summary = "Get paginated transaction history for a specific account")
    public ResponseEntity<PagedResponseDTO<TransactionResponseDTO>> getTransactionsByAccount(
            @PathVariable String accountNumber,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(transactionService.getTransactionsByAccount(accountNumber, page, size));
    }
}
