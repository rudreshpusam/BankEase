package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.dto.SupportTicketRequestDTO;
import com.example.bankingmanagement.dto.SupportTicketResolveDTO;
import com.example.bankingmanagement.dto.SupportTicketResponseDTO;
import com.example.bankingmanagement.service.SupportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/support")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Support & Disputes", description = "Raise chargebacks/transaction disputes and resolve tickets (MANAGE_SUPPORT)")
public class SupportController {

    private final SupportService supportService;

    @PostMapping("/tickets")
    @Operation(summary = "Raise a support ticket or transaction dispute")
    public ResponseEntity<SupportTicketResponseDTO> create(@Valid @RequestBody SupportTicketRequestDTO request) {
        return new ResponseEntity<>(supportService.createTicket(request), HttpStatus.CREATED);
    }

    @GetMapping("/tickets")
    @Operation(summary = "Get paginated support tickets")
    public ResponseEntity<PagedResponseDTO<SupportTicketResponseDTO>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(supportService.getTickets(page, size));
    }

    @PatchMapping("/tickets/{ticketNumber}/resolve")
    @Operation(summary = "Update/resolve a dispute ticket with optional refund (Admin or MANAGE_SUPPORT)")
    public ResponseEntity<SupportTicketResponseDTO> resolve(
            @PathVariable String ticketNumber,
            @Valid @RequestBody SupportTicketResolveDTO request
    ) {
        return ResponseEntity.ok(supportService.resolveTicket(ticketNumber, request));
    }
}
