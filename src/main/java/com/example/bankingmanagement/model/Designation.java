package com.example.bankingmanagement.model;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

import static com.example.bankingmanagement.model.Permission.*;

/**
 * Job role of a bank employee. Each role brings a default set of permissions and approval limits.
 * The admin picks the role when hiring and can still tick or untick single permissions afterwards.
 * Limits (in rupees) say the most the role may approve for a loan, an insurance claim payout and a
 * checker (maker-checker) approval. Anything above goes to the Branch Manager, whose limits are
 * {@code null}, meaning no limit. A limit applies only when the employee also has the matching permission.
 */
public enum Designation {

    BRANCH_MANAGER("Branch Manager", "Runs the branch. Approves anything above other staff limits, and approves interest rate changes.",
            EnumSet.allOf(Permission.class), null, null, null),

    OPERATIONS_MANAGER("Operations Manager", "Runs day-to-day operations and is the checker for high-value transfers.",
            EnumSet.of(MANAGE_ACCOUNTS, PROCESS_TRANSACTIONS, CHECKER, MANAGE_CARDS, MANAGE_SUPPORT, VIEW_REPORTS),
            Limits.LAKH_5, Limits.LAKH_2, Limits.LAKH_10),

    LOAN_OFFICER("Loan Officer", "Reviews loan applications and approves loans within their limit.",
            EnumSet.of(MANAGE_LOANS, VIEW_REPORTS),
            Limits.LAKH_5, Limits.LAKH_2, Limits.LAKH_2),

    RELATIONSHIP_MANAGER("Relationship Manager", "Looks after customers' investments and insurance, and settles claims within their limit.",
            EnumSet.of(MANAGE_CUSTOMERS, MANAGE_INVESTMENTS, MANAGE_INSURANCE, VIEW_REPORTS),
            Limits.LAKH_5, Limits.LAKH_2, Limits.LAKH_2),

    CUSTOMER_SERVICE_OFFICER("Customer Service Officer", "Onboards customers, opens accounts, issues cards and handles complaints.",
            EnumSet.of(MANAGE_CUSTOMERS, MANAGE_ACCOUNTS, MANAGE_CARDS, MANAGE_SUPPORT),
            Limits.LAKH_5, Limits.LAKH_2, Limits.LAKH_2),

    TREASURY_OFFICER("Treasury Officer", "Watches market and RBI rates and proposes interest rate changes for the Branch Manager to approve.",
            EnumSet.of(PROPOSE_RATES, VIEW_REPORTS),
            Limits.LAKH_5, Limits.LAKH_2, Limits.LAKH_2),

    TELLER("Teller", "Handles cash deposits, withdrawals and counter transactions.",
            EnumSet.of(PROCESS_TRANSACTIONS),
            Limits.LAKH_5, Limits.LAKH_2, Limits.LAKH_2);

    private static final class Limits {
        static final BigDecimal LAKH_2 = new BigDecimal("200000.00");
        static final BigDecimal LAKH_5 = new BigDecimal("500000.00");
        static final BigDecimal LAKH_10 = new BigDecimal("1000000.00");
    }

    private final String label;
    private final String description;
    private final Set<Permission> defaultPermissions;
    private final BigDecimal loanApprovalLimit;
    private final BigDecimal claimApprovalLimit;
    private final BigDecimal checkerApprovalLimit;

    Designation(String label, String description, Set<Permission> defaultPermissions,
                BigDecimal loanApprovalLimit, BigDecimal claimApprovalLimit, BigDecimal checkerApprovalLimit) {
        this.label = label;
        this.description = description;
        this.defaultPermissions = Collections.unmodifiableSet(EnumSet.copyOf(defaultPermissions));
        this.loanApprovalLimit = loanApprovalLimit;
        this.claimApprovalLimit = claimApprovalLimit;
        this.checkerApprovalLimit = checkerApprovalLimit;
    }

    public String getLabel() { return label; }
    public String getDescription() { return description; }
    public Set<Permission> getDefaultPermissions() { return defaultPermissions; }
    public BigDecimal getLoanApprovalLimit() { return loanApprovalLimit; }
    public BigDecimal getClaimApprovalLimit() { return claimApprovalLimit; }
    public BigDecimal getCheckerApprovalLimit() { return checkerApprovalLimit; }
}
