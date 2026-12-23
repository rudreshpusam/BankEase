package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.InterestRate;
import com.example.bankingmanagement.model.RateChangeStatus;
import com.example.bankingmanagement.model.RateCode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface InterestRateRepository extends JpaRepository<InterestRate, Long> {

    Optional<InterestRate> findFirstByRateCodeAndStatusAndEffectiveFromLessThanEqualOrderByEffectiveFromDescIdDesc(
            RateCode rateCode, RateChangeStatus status, LocalDate date);

    List<InterestRate> findByStatusAndEffectiveFromAfterOrderByEffectiveFromAsc(RateChangeStatus status, LocalDate date);

    Page<InterestRate> findAllByOrderByProposedAtDescIdDesc(Pageable pageable);

    Page<InterestRate> findByStatusOrderByProposedAtDescIdDesc(RateChangeStatus status, Pageable pageable);

    boolean existsByRateCodeAndStatus(RateCode rateCode, RateChangeStatus status);
}
