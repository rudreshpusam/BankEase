package com.example.bankingmanagement.repository;

import java.util.Collection;
import com.example.bankingmanagement.model.DebitCard;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DebitCardRepository extends JpaRepository<DebitCard, Long> {
    boolean existsByCardNumber(String cardNumber);
    Page<DebitCard> findByCustomerId(Long customerId, Pageable pageable);
    Page<DebitCard> findByCustomerHomeBranchIdIn(Collection<Long> branchIds, Pageable pageable);
}
