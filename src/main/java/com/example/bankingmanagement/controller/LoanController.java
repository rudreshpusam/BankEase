package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.LoanRequestDTO;
import com.example.bankingmanagement.dto.LoanResponseDTO;
import com.example.bankingmanagement.dto.LoanReviewDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.service.LoanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/loans")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Loans", description = "Loan application, approval/disbursement (MANAGE_LOANS), and EMI repayments")
public class LoanController {

    private final LoanService loanService;

    @PostMapping("/apply")
    @Operation(summary = "Apply for a new bank loan")
    public ResponseEntity<LoanResponseDTO> apply(@Valid @RequestBody LoanRequestDTO request) {
        return new ResponseEntity<>(loanService.applyForLoan(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Get paginated loans (Staff with MANAGE_LOANS sees all; Customer sees own)")
    public ResponseEntity<PagedResponseDTO<LoanResponseDTO>> getLoans(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(loanService.getLoans(page, size));
    }

    @PatchMapping("/{loanNumber}/review")
    @Operation(summary = "Approve (and disburse) or reject a pending loan (Admin or MANAGE_LOANS)")
    public ResponseEntity<LoanResponseDTO> reviewLoan(
            @PathVariable String loanNumber,
            @Valid @RequestBody LoanReviewDTO request
    ) {
        return ResponseEntity.ok(loanService.reviewLoan(loanNumber, request.getApprove()));
    }

    @PostMapping("/{loanNumber}/pay-emi")
    @Operation(summary = "Pay next monthly EMI installment from linked account")
    public ResponseEntity<LoanResponseDTO> payEmi(@PathVariable String loanNumber) {
        return ResponseEntity.ok(loanService.payEmi(loanNumber));
    }
}
