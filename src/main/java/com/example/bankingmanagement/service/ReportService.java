package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.BankSummaryReportDTO;
import com.example.bankingmanagement.model.Permission;
import com.example.bankingmanagement.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.TreeSet;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final BankSummaryService bankSummaryService;
    private final CurrentUserService currentUserService;

    /** The whole bank for the admin, and their own branch for an employee. */
    public BankSummaryReportDTO getBankSummary() {
        return bankSummaryService.summarize(new TreeSet<>(currentUserService.branchesFor(Permission.VIEW_REPORTS)));
    }
}
