package com.example.bankingmanagement.repository;

import java.util.Collection;
import com.example.bankingmanagement.model.Nominee;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface NomineeRepository extends JpaRepository<Nominee, Long> {
    Page<Nominee> findByCustomerIdOrderByCreatedAtDesc(Long customerId, Pageable pageable);
    Page<Nominee> findByCustomerHomeBranchIdInOrderByCreatedAtDesc(Collection<Long> branchIds, Pageable pageable);
}
