package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.UpiProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

@Repository
public interface UpiProfileRepository extends JpaRepository<UpiProfile, Long> {
    Optional<UpiProfile> findByVpa(String vpa);
    boolean existsByVpa(String vpa);
    Page<UpiProfile> findByCustomerId(Long customerId, Pageable pageable);
    Page<UpiProfile> findByCustomerHomeBranchIdIn(Collection<Long> branchIds, Pageable pageable);
}
