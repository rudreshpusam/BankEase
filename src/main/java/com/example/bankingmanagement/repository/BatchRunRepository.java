package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.BatchRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BatchRunRepository extends JpaRepository<BatchRun, Long> {
    boolean existsByJobAndPeriod(String job, String period);
    Optional<BatchRun> findByJobAndPeriod(String job, String period);

    /** Latest period this job ran for. Periods are ISO text (2026-12, 2026-12-23), so text order is date order. */
    Optional<BatchRun> findFirstByJobOrderByPeriodDesc(String job);
}
