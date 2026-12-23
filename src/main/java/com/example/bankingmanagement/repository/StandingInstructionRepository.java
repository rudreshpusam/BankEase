package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.StandingInstruction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.time.LocalDate;
import java.util.List;

@Repository
public interface StandingInstructionRepository extends JpaRepository<StandingInstruction, Long> {
    Page<StandingInstruction> findByCustomerIdOrderByCreatedAtDesc(Long customerId, Pageable pageable);
    List<StandingInstruction> findByActiveTrueAndNextRunDateLessThanEqual(LocalDate date);
    Page<StandingInstruction> findByCustomerHomeBranchIdInOrderByCreatedAtDesc(Collection<Long> branchIds, Pageable pageable);
}
