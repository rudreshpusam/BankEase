package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.BankSummaryReportDTO;
import com.example.bankingmanagement.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Reports", description = "Bank-wide summary analytics (Admin or VIEW_REPORTS)")
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/summary")
    @Operation(summary = "Get bank-wide operational summary metrics")
    public ResponseEntity<BankSummaryReportDTO> getSummary() {
        return ResponseEntity.ok(reportService.getBankSummary());
    }
}
