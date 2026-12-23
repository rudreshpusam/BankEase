package com.example.bankingmanagement.repository;

import java.util.Collection;
import com.example.bankingmanagement.model.CreditCard;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CreditCardRepository extends JpaRepository<CreditCard, Long> {
    boolean existsByCardNumber(String cardNumber);
    Page<CreditCard> findByCustomerIdOrderByCreatedAtDesc(Long customerId, Pageable pageable);
    Page<CreditCard> findByCustomerHomeBranchIdInOrderByCreatedAtDesc(Collection<Long> branchIds, Pageable pageable);
}
