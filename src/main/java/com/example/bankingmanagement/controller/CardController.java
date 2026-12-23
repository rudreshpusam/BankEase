package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.*;
import com.example.bankingmanagement.service.CardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cards")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Debit Cards", description = "Issue virtual/debit cards, block/unblock cards, and adjust daily limits")
public class CardController {

    private final CardService cardService;

    @PostMapping
    @Operation(summary = "Issue a new debit card for an active account")
    public ResponseEntity<DebitCardResponseDTO> issueCard(@Valid @RequestBody DebitCardRequestDTO request) {
        return new ResponseEntity<>(cardService.issueCard(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Get paginated debit cards")
    public ResponseEntity<PagedResponseDTO<DebitCardResponseDTO>> getCards(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(cardService.getCards(page, size));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Block or activate a debit card")
    public ResponseEntity<DebitCardResponseDTO> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody DebitCardStatusDTO request
    ) {
        return ResponseEntity.ok(cardService.updateStatus(id, request.getStatus()));
    }

    @PatchMapping("/{id}/limit")
    @Operation(summary = "Update card daily spending limit")
    public ResponseEntity<DebitCardResponseDTO> updateLimit(
            @PathVariable Long id,
            @Valid @RequestBody DebitCardLimitDTO request
    ) {
        return ResponseEntity.ok(cardService.updateLimit(id, request.getDailyLimit()));
    }
}
