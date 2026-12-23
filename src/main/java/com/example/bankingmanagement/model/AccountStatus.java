package com.example.bankingmanagement.model;

public enum AccountStatus {
    /** A customer applied for it; a bank employee still has to approve it. */
    PENDING,
    ACTIVE,
    FROZEN,
    CLOSED,
    /** The application was turned down. Final: the customer can apply again. */
    REJECTED
}
