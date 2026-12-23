package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.PlanStatus;
import com.example.bankingmanagement.model.SwpPlan;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface SwpPlanRepository extends JpaRepository<SwpPlan, Long> {
    Optional<SwpPlan> findBySwpNumber(String swpNumber);
    Page<SwpPlan> findByCustomerId(Long customerId, Pageable pageable);
    List<SwpPlan> findByStatusAndNextPayoutDateLessThanEqual(PlanStatus status, LocalDate date);
    Page<SwpPlan> findByCustomerHomeBranchIdIn(Collection<Long> branchIds, Pageable pageable);
    long countByStatusAndCustomerHomeBranchIdIn(PlanStatus status, Collection<Long> branchIds);
}
