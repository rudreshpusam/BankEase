package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.service.BankingSchedulerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/scheduler")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Scheduled Batch Jobs", description = "Admin triggers for daily auto-debit/maturity batch and monthly savings interest")
public class SchedulerController {

    private final BankingSchedulerService schedulerService;

    @PostMapping("/run-daily")
    @Operation(summary = "Manually trigger daily banking batch (Standing Instructions, NEFT/RTGS settlement, FD/SIP/SWP/RD)")
    public ResponseEntity<Map<String, Integer>> runDaily() {
        return ResponseEntity.ok(schedulerService.runDailyBatch());
    }

    @PostMapping("/run-monthly-interest")
    @Operation(summary = "Manually trigger monthly savings account interest credit")
    public ResponseEntity<Map<String, Integer>> runMonthlyInterest() {
        return ResponseEntity.ok(Map.of("savingsAccountsCredited", schedulerService.creditMonthlySavingsInterest()));
    }
}
