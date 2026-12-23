package com.example.bankingmanagement.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** One run of a periodic job, e.g. SAVINGS_INTEREST for 2026-12, so it can only run once per period. */
@Entity
@Table(name = "batch_runs", uniqueConstraints = @UniqueConstraint(name = "uk_batch_runs_job_period", columnNames = {"job", "period"}))
@Data
@NoArgsConstructor
public class BatchRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String job;

    @Column(nullable = false, length = 20)
    private String period;

    @Column(nullable = false)
    private LocalDateTime ranAt;

    @Column(nullable = false)
    private int resultCount;
}
