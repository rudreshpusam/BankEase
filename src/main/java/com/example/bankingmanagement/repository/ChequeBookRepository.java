package com.example.bankingmanagement.repository;

import java.util.Collection;
import com.example.bankingmanagement.model.ChequeBook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ChequeBookRepository extends JpaRepository<ChequeBook, Long> {
    Page<ChequeBook> findByCustomerIdOrderByIssuedAtDesc(Long customerId, Pageable pageable);
    Page<ChequeBook> findByCustomerHomeBranchIdInOrderByIssuedAtDesc(Collection<Long> branchIds, Pageable pageable);
}
