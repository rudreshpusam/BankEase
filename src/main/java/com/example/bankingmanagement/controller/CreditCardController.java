package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.*;
import com.example.bankingmanagement.service.CreditCardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credit-cards")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Credit Cards", description = "Credit card issuance, spend with reward points, billing statements, and payments")
public class CreditCardController {

    private final CreditCardService creditCardService;

    @PostMapping
    @Operation(summary = "Issue a new Credit Card")
    public ResponseEntity<CreditCardResponseDTO> issue(@Valid @RequestBody CreditCardRequestDTO request) {
        return new ResponseEntity<>(creditCardService.issueCard(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "List paginated Credit Cards")
    public ResponseEntity<PagedResponseDTO<CreditCardResponseDTO>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(creditCardService.getCards(page, size));
    }

    @PostMapping("/{id}/spend")
    @Operation(summary = "Charge a purchase on the credit card (earns reward points)")
    public ResponseEntity<CreditCardResponseDTO> spend(@PathVariable Long id, @Valid @RequestBody CreditCardSpendDTO request) {
        return ResponseEntity.ok(creditCardService.spend(id, request));
    }

    @PostMapping("/{id}/generate-statement")
    @Operation(summary = "Generate monthly billing statement with minimum due")
    public ResponseEntity<CreditCardStatementDTO> generateStatement(@PathVariable Long id) {
        return new ResponseEntity<>(creditCardService.generateStatement(id), HttpStatus.CREATED);
    }

    @GetMapping("/{id}/statements")
    @Operation(summary = "Get paginated billing statements for a credit card")
    public ResponseEntity<PagedResponseDTO<CreditCardStatementDTO>> statements(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(creditCardService.getStatements(id, page, size));
    }

    @PostMapping("/{id}/pay")
    @Operation(summary = "Pay credit card bill from linked bank account")
    public ResponseEntity<CreditCardResponseDTO> pay(@PathVariable Long id, @Valid @RequestBody CreditCardPayDTO request) {
        return ResponseEntity.ok(creditCardService.payBill(id, request));
    }
}
