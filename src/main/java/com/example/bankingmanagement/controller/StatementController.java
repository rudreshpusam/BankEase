package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.service.StatementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/statements")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Statements & Tax Certificates", description = "Downloadable PDF/CSV bank statements, loan amortization schedules, and TDS tax certificates")
public class StatementController {

    private final StatementService statementService;

    @GetMapping(value = "/account/{accountNumber}/csv", produces = "text/csv")
    @Operation(summary = "Download account transaction statement as CSV")
    public ResponseEntity<String> downloadCsv(@PathVariable String accountNumber) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=statement-" + accountNumber + ".csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(statementService.generateAccountCsv(accountNumber));
    }

    @GetMapping(value = "/account/{accountNumber}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Download account transaction statement as PDF")
    public ResponseEntity<byte[]> downloadPdf(@PathVariable String accountNumber) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=statement-" + accountNumber + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(statementService.generateAccountPdf(accountNumber));
    }

    @GetMapping(value = "/loan/{loanNumber}/amortization/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Download Loan Amortization Schedule PDF")
    public ResponseEntity<byte[]> downloadLoanAmortization(@PathVariable String loanNumber) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=amortization-" + loanNumber + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(statementService.generateLoanAmortizationPdf(loanNumber));
    }

    @GetMapping(value = "/tax-certificate/{customerId}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Download Annual Interest & TDS Tax Certificate PDF")
    public ResponseEntity<byte[]> downloadTaxCertificate(@PathVariable Long customerId) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=tax-certificate-" + customerId + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(statementService.generateTaxCertificatePdf(customerId));
    }
}
