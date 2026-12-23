package com.example.bankingmanagement.model;

import java.math.BigDecimal;

/**
 * Every interest rate the bank publishes. The rate in force for each code is kept in the
 * interest_rates table with its history; {@link #getStartingRate()} is only the value seeded
 * by the V4 migration.
 */
public enum RateCode {
    SAVINGS("Savings account", "Savings", "Credited monthly on the balance", "3.50"),
    FD_UNDER_1Y("Fixed deposit: under 1 year", "Fixed deposits", "Tenure below 12 months", "6.50"),
    FD_1Y_TO_2Y("Fixed deposit: 1 to 2 years", "Fixed deposits", "Tenure of 12 to 23 months", "7.00"),
    FD_2Y_PLUS("Fixed deposit: 2 years or more", "Fixed deposits", "Tenure of 24 months or more", "7.50"),
    RD_UNDER_1Y("Recurring deposit: under 1 year", "Recurring deposits", "Tenure below 12 months", "6.75"),
    RD_1Y_PLUS("Recurring deposit: 1 year or more", "Recurring deposits", "Tenure of 12 months or more", "7.25"),
    LOAN_HOME("Home loan", "Loans", "Per year, fixed for the life of the loan", "8.50"),
    LOAN_EDUCATION("Education loan", "Loans", "Per year, fixed for the life of the loan", "8.00"),
    LOAN_AUTO("Car loan", "Loans", "Per year, fixed for the life of the loan", "9.25"),
    LOAN_BUSINESS("Business loan", "Loans", "Per year, fixed for the life of the loan", "10.75"),
    LOAN_PERSONAL("Personal loan", "Loans", "Per year, fixed for the life of the loan", "11.50");

    private final String label;
    private final String group;
    private final String detail;
    private final BigDecimal startingRate;

    RateCode(String label, String group, String detail, String startingRate) {
        this.label = label;
        this.group = group;
        this.detail = detail;
        this.startingRate = new BigDecimal(startingRate);
    }

    public String getLabel() { return label; }
    public String getGroup() { return group; }
    public String getDetail() { return detail; }
    public BigDecimal getStartingRate() { return startingRate; }

    public static RateCode forFixedDeposit(int tenureMonths) {
        if (tenureMonths >= 24) return FD_2Y_PLUS;
        if (tenureMonths >= 12) return FD_1Y_TO_2Y;
        return FD_UNDER_1Y;
    }

    public static RateCode forRecurringDeposit(int tenureMonths) {
        return tenureMonths >= 12 ? RD_1Y_PLUS : RD_UNDER_1Y;
    }

    public static RateCode forLoan(LoanType type) {
        return switch (type) {
            case HOME -> LOAN_HOME;
            case EDUCATION -> LOAN_EDUCATION;
            case AUTO -> LOAN_AUTO;
            case BUSINESS -> LOAN_BUSINESS;
            case PERSONAL -> LOAN_PERSONAL;
        };
    }
}
