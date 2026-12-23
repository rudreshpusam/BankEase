package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.FdStatus;
import com.example.bankingmanagement.model.FixedDeposit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface FixedDepositRepository extends JpaRepository<FixedDeposit, Long> {
    Optional<FixedDeposit> findByFdNumber(String fdNumber);
    Page<FixedDeposit> findByCustomerId(Long customerId, Pageable pageable);
    List<FixedDeposit> findByCustomerId(Long customerId);
    List<FixedDeposit> findByStatusAndMaturityDateLessThanEqual(FdStatus status, LocalDate date);
    Page<FixedDeposit> findByCustomerHomeBranchIdIn(Collection<Long> branchIds, Pageable pageable);
    long countByStatusAndCustomerHomeBranchIdIn(FdStatus status, Collection<Long> branchIds);
}
