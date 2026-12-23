package com.example.bankingmanagement.repository;

import java.util.Collection;
import com.example.bankingmanagement.model.Beneficiary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface BeneficiaryRepository extends JpaRepository<Beneficiary, Long> {
    Page<Beneficiary> findByCustomerId(Long customerId, Pageable pageable);
    Page<Beneficiary> findByCustomerHomeBranchIdIn(Collection<Long> branchIds, Pageable pageable);
}
