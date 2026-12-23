package com.example.bankingmanagement.model;

public enum LockerStatus {
    OCCUPIED,
    /** The customer asked to give the locker up. It stays theirs until a bank employee approves. */
    SURRENDER_PENDING,
    SURRENDERED
}
