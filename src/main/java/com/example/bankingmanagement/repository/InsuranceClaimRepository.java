package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.ClaimStatus;
import com.example.bankingmanagement.model.InsuranceClaim;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

@Repository
public interface InsuranceClaimRepository extends JpaRepository<InsuranceClaim, Long> {
    Optional<InsuranceClaim> findByClaimNumber(String claimNumber);

    @Query("SELECT c FROM InsuranceClaim c WHERE c.policy.customer.id = :customerId")
    Page<InsuranceClaim> findByCustomerId(@Param("customerId") Long customerId, Pageable pageable);

    java.util.List<InsuranceClaim> findByPolicyId(Long policyId);
    Page<InsuranceClaim> findByPolicyCustomerHomeBranchIdIn(Collection<Long> branchIds, Pageable pageable);
    long countByStatusAndPolicyCustomerHomeBranchIdIn(ClaimStatus status, Collection<Long> branchIds);
}
