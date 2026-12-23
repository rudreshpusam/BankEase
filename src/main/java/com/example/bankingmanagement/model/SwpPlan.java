package com.example.bankingmanagement.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "swp_plans")
@Data
@lombok.EqualsAndHashCode(callSuper = false)
@NoArgsConstructor
@AllArgsConstructor
public class SwpPlan extends VersionedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 24)
    private String swpNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "linked_account_id", nullable = false)
    private Account linkedAccount;

    @Column(nullable = false)
    private String fundName;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal initialCorpus;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal remainingCorpus;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal withdrawalAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SwpFrequency frequency;

    @Column(nullable = false)
    private Integer payoutsCompleted = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PlanStatus status;

    private LocalDate nextPayoutDate;
    private LocalDateTime createdAt;
}
