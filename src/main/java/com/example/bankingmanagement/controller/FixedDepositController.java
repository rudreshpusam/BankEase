package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.FixedDepositRequestDTO;
import com.example.bankingmanagement.dto.FixedDepositResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.service.FixedDepositService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/fds")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Fixed Deposits", description = "Book Fixed Deposits, compute maturity returns, and process withdrawals")
public class FixedDepositController {

    private final FixedDepositService fixedDepositService;

    @PostMapping
    @Operation(summary = "Open a new Fixed Deposit (debits principal from linked account)")
    public ResponseEntity<FixedDepositResponseDTO> createFd(@Valid @RequestBody FixedDepositRequestDTO request) {
        return new ResponseEntity<>(fixedDepositService.createFd(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Get paginated Fixed Deposits")
    public ResponseEntity<PagedResponseDTO<FixedDepositResponseDTO>> getFds(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(fixedDepositService.getFds(page, size));
    }

    @PostMapping("/{fdNumber}/withdraw")
    @Operation(summary = "Withdraw / close a Fixed Deposit back to linked account")
    public ResponseEntity<FixedDepositResponseDTO> withdrawFd(@PathVariable String fdNumber) {
        return ResponseEntity.ok(fixedDepositService.withdrawFd(fdNumber));
    }
}
