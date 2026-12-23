package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.ClearingStatus;
import com.example.bankingmanagement.model.ExternalTransfer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ExternalTransferRepository extends JpaRepository<ExternalTransfer, Long> {
    Optional<ExternalTransfer> findByReferenceNumber(String referenceNumber);
    Page<ExternalTransfer> findBySourceAccountCustomerIdOrderByCreatedAtDesc(Long customerId, Pageable pageable);
    List<ExternalTransfer> findByClearingStatus(ClearingStatus status);
    Page<ExternalTransfer> findBySourceAccountCustomerHomeBranchIdInOrderByCreatedAtDesc(Collection<Long> branchIds, Pageable pageable);
}
