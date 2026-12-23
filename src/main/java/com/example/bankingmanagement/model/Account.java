package com.example.bankingmanagement.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "accounts")
@Data
@EqualsAndHashCode(exclude = "jointHolders")
@ToString(exclude = "jointHolders")
@NoArgsConstructor
@AllArgsConstructor
public class Account extends VersionedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String accountNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountType accountType;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "account_joint_holders",
            joinColumns = @JoinColumn(name = "account_id"),
            inverseJoinColumns = @JoinColumn(name = "customer_id")
    )
    private Set<Customer> jointHolders = new HashSet<>();

    /** Opening balance the customer asked for. It moves from {@link #openingFromAccount} only on approval. */
    @Column(precision = 19, scale = 2)
    private BigDecimal openingAmount;

    @Column(length = 20)
    private String openingFromAccount;

    /** Employee who approved, rejected or opened the account. Empty for accounts from before approvals existed. */
    private String reviewedBy;
    private LocalDateTime reviewedAt;
    private String reviewRemarks;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
