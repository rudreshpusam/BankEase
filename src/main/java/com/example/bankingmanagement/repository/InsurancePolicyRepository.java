package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.InsurancePolicy;
import com.example.bankingmanagement.model.PolicyStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

@Repository
public interface InsurancePolicyRepository extends JpaRepository<InsurancePolicy, Long> {
    Optional<InsurancePolicy> findByPolicyNumber(String policyNumber);
    Page<InsurancePolicy> findByCustomerId(Long customerId, Pageable pageable);
    Page<InsurancePolicy> findByCustomerHomeBranchIdIn(Collection<Long> branchIds, Pageable pageable);
    long countByStatusAndCustomerHomeBranchIdIn(PolicyStatus status, Collection<Long> branchIds);
}
