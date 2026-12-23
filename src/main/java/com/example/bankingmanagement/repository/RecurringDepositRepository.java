package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.FdStatus;
import com.example.bankingmanagement.model.RecurringDeposit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface RecurringDepositRepository extends JpaRepository<RecurringDeposit, Long> {
    Optional<RecurringDeposit> findByRdNumber(String rdNumber);
    Page<RecurringDeposit> findByCustomerIdOrderByCreatedAtDesc(Long customerId, Pageable pageable);
    List<RecurringDeposit> findByCustomerId(Long customerId);
    List<RecurringDeposit> findByStatusAndNextInstallmentDateLessThanEqual(FdStatus status, LocalDate date);
    long countByStatus(FdStatus status);
    Page<RecurringDeposit> findByCustomerHomeBranchIdInOrderByCreatedAtDesc(Collection<Long> branchIds, Pageable pageable);
}
