package com.example.bankingmanagement.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One rate change for one product. Rows are never edited after review, so the table is the rate history.
 * The rate in force on a date is the latest APPROVED row whose effectiveFrom is on or before that date.
 */
@Entity
@Table(name = "interest_rates")
@Data
@lombok.EqualsAndHashCode(callSuper = false)
@NoArgsConstructor
@AllArgsConstructor
public class InterestRate extends VersionedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private RateCode rateCode;

    /** Annual rate in percent, e.g. 7.25. */
    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal annualRate;

    /** The rate that was in force when this change was proposed, for the history view. */
    @Column(precision = 5, scale = 2)
    private BigDecimal previousRate;

    @Column(nullable = false)
    private LocalDate effectiveFrom;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RateChangeStatus status;

    private String reason;

    @Column(nullable = false)
    private String proposedBy;

    @Column(nullable = false)
    private LocalDateTime proposedAt;

    private String reviewedBy;
    private LocalDateTime reviewedAt;
    private String remarks;
}
