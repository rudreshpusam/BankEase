package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.Loan;
import com.example.bankingmanagement.model.LoanStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

@Repository
public interface LoanRepository extends JpaRepository<Loan, Long> {
    Optional<Loan> findByLoanNumber(String loanNumber);
    Page<Loan> findByCustomerId(Long customerId, Pageable pageable);
    Page<Loan> findByCustomerHomeBranchIdIn(Collection<Long> branchIds, Pageable pageable);
    long countByStatusAndCustomerHomeBranchIdIn(LoanStatus status, Collection<Long> branchIds);
}
