package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.ForexWallet;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

@Repository
public interface ForexWalletRepository extends JpaRepository<ForexWallet, Long> {
    Optional<ForexWallet> findByCustomerIdAndCurrency(Long customerId, String currency);
    Page<ForexWallet> findByCustomerIdOrderByCreatedAtDesc(Long customerId, Pageable pageable);
    Page<ForexWallet> findByCustomerHomeBranchIdInOrderByCreatedAtDesc(Collection<Long> branchIds, Pageable pageable);
}
