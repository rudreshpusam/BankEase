package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.ApprovalRequest;
import com.example.bankingmanagement.model.ApprovalStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.Optional;

@Repository
public interface ApprovalRequestRepository extends JpaRepository<ApprovalRequest, Long> {
    Optional<ApprovalRequest> findByRequestNumber(String requestNumber);
    long countByStatus(ApprovalStatus status);

    /** A request belongs to the branch of the account the money leaves, or for a loan, the account it is paid into. */
    @Query("SELECT r FROM ApprovalRequest r WHERE EXISTS (SELECT 1 FROM Account a"
            + " WHERE a.accountNumber = COALESCE(r.sourceAccountNumber, r.targetAccountNumber)"
            + " AND a.customer.homeBranch.id IN :branchIds) ORDER BY r.createdAt DESC")
    Page<ApprovalRequest> findInBranches(@Param("branchIds") Collection<Long> branchIds, Pageable pageable);
}
