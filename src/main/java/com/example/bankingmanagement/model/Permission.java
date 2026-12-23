package com.example.bankingmanagement.model;

public enum Permission {
    MANAGE_CUSTOMERS,
    MANAGE_ACCOUNTS,
    PROCESS_TRANSACTIONS,
    MANAGE_LOANS,
    MANAGE_INVESTMENTS,
    MANAGE_INSURANCE,
    MANAGE_CARDS,
    MANAGE_SUPPORT,
    CHECKER,
    VIEW_REPORTS,
    /** Propose a change to an interest rate (Treasury). */
    PROPOSE_RATES,
    /** Approve or reject a proposed interest rate change. */
    APPROVE_RATES
}
