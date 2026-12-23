package com.example.bankingmanagement.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "lockers")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Locker {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String lockerNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "linked_account_id", nullable = false)
    private Account linkedAccount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LockerSize size;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal annualRent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LockerStatus status;

    private LocalDate allocatedDate;
    private LocalDate nextRentDueDate;
    private LocalDateTime createdAt;

    /** When the customer last asked to surrender the locker. Empty if they never did. */
    private LocalDateTime surrenderRequestedAt;

    /** Employee who decided the latest surrender, or surrendered the locker at the counter. */
    private String surrenderReviewedBy;
    private LocalDateTime surrenderReviewedAt;
    private String surrenderRemarks;
}
