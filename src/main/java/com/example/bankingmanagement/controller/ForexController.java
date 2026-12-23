package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.ForexConvertRequestDTO;
import com.example.bankingmanagement.dto.ForexWalletResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.service.ForexService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/forex")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Multi-Currency & Forex", description = "Live exchange rates, multi-currency forex wallets, and INR <-> FX conversion")
public class ForexController {

    private final ForexService forexService;

    @GetMapping("/rates")
    @Operation(summary = "Get supported foreign currency exchange rates against INR")
    public ResponseEntity<Map<String, BigDecimal>> rates() {
        return ResponseEntity.ok(forexService.getRates());
    }

    @PostMapping("/buy")
    @Operation(summary = "Convert INR from bank account into a foreign currency wallet")
    public ResponseEntity<ForexWalletResponseDTO> buy(@Valid @RequestBody ForexConvertRequestDTO request) {
        return ResponseEntity.ok(forexService.buyForeignCurrency(request));
    }

    @PostMapping("/sell")
    @Operation(summary = "Convert foreign currency wallet balance back to INR account")
    public ResponseEntity<ForexWalletResponseDTO> sell(@Valid @RequestBody ForexConvertRequestDTO request) {
        return ResponseEntity.ok(forexService.sellForeignCurrency(request));
    }

    @GetMapping("/wallets")
    @Operation(summary = "List paginated multi-currency forex wallets")
    public ResponseEntity<PagedResponseDTO<ForexWalletResponseDTO>> wallets(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(forexService.getWallets(page, size));
    }
}
