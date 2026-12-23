package com.example.bankingmanagement.repository;

import java.util.Collection;
import com.example.bankingmanagement.model.BillPayment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface BillPaymentRepository extends JpaRepository<BillPayment, Long> {
    Page<BillPayment> findByCustomerIdOrderByPaidAtDesc(Long customerId, Pageable pageable);
    Page<BillPayment> findByCustomerHomeBranchIdInOrderByPaidAtDesc(Collection<Long> branchIds, Pageable pageable);
}
