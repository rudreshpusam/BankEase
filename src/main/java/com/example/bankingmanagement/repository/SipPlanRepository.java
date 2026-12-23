package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.PlanStatus;
import com.example.bankingmanagement.model.SipPlan;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface SipPlanRepository extends JpaRepository<SipPlan, Long> {
    Optional<SipPlan> findBySipNumber(String sipNumber);
    Page<SipPlan> findByCustomerId(Long customerId, Pageable pageable);
    List<SipPlan> findByStatusAndNextInstallmentDateLessThanEqual(PlanStatus status, LocalDate date);
    Page<SipPlan> findByCustomerHomeBranchIdIn(Collection<Long> branchIds, Pageable pageable);
    long countByStatusAndCustomerHomeBranchIdIn(PlanStatus status, Collection<Long> branchIds);
}
