package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.*;
import com.example.bankingmanagement.service.ChequeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/cheques")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Cheque Management", description = "Request cheque books, track leaves, clear cheques, and stop payments")
public class ChequeController {

    private final ChequeService chequeService;

    @PostMapping("/books")
    @Operation(summary = "Request a new cheque book")
    public ResponseEntity<ChequeBookResponseDTO> issueBook(@Valid @RequestBody ChequeBookRequestDTO request) {
        return new ResponseEntity<>(chequeService.issueChequeBook(request), HttpStatus.CREATED);
    }

    @GetMapping("/books")
    @Operation(summary = "List paginated cheque books")
    public ResponseEntity<PagedResponseDTO<ChequeBookResponseDTO>> listBooks(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(chequeService.getChequeBooks(page, size));
    }

    @GetMapping("/books/{bookId}/leaves")
    @Operation(summary = "View all cheque leaves inside a cheque book")
    public ResponseEntity<List<ChequeLeafResponseDTO>> leaves(@PathVariable Long bookId) {
        return ResponseEntity.ok(chequeService.getLeaves(bookId));
    }

    @PostMapping("/clear")
    @Operation(summary = "Clear a cheque against the linked account")
    public ResponseEntity<ChequeLeafResponseDTO> clear(@Valid @RequestBody ChequeClearRequestDTO request) {
        return ResponseEntity.ok(chequeService.clearCheque(request));
    }

    @PostMapping("/{chequeNumber}/stop")
    @Operation(summary = "Stop payment on an unused cheque")
    public ResponseEntity<ChequeLeafResponseDTO> stop(@PathVariable String chequeNumber) {
        return ResponseEntity.ok(chequeService.stopCheque(chequeNumber));
    }
}
