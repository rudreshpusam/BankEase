package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.Account;
import com.example.bankingmanagement.model.AccountStatus;
import com.example.bankingmanagement.model.AccountType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByAccountNumber(String accountNumber);

    boolean existsByAccountNumber(String accountNumber);

    Page<Account> findByCustomerId(Long customerId, Pageable pageable);

    List<Account> findByCustomerId(Long customerId);

    List<Account> findByAccountTypeAndStatus(AccountType accountType, AccountStatus status);

    Page<Account> findByStatusAndCustomerHomeBranchIdInOrderByCreatedAtAsc(
            AccountStatus status, Collection<Long> branchIds, Pageable pageable);

    long countByStatusNotInAndCustomerHomeBranchIdIn(Collection<AccountStatus> statuses, Collection<Long> branchIds);

    @Query("SELECT COALESCE(SUM(a.balance), 0) FROM Account a WHERE a.customer.homeBranch.id IN :branchIds")
    BigDecimal sumBalanceInBranches(@Param("branchIds") Collection<Long> branchIds);

    @Query("SELECT DISTINCT a FROM Account a LEFT JOIN a.jointHolders j WHERE a.customer.id = :customerId OR j.id = :customerId")
    Page<Account> findByCustomerOrJointHolder(@Param("customerId") Long customerId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.accountNumber = :accountNumber")
    Optional<Account> findByAccountNumberForUpdate(@Param("accountNumber") String accountNumber);

    Page<Account> findByCustomerHomeBranchIdIn(Collection<Long> branchIds, Pageable pageable);

    /** A customer's own and joint accounts, without joint accounts that belong to another branch. */
    @Query("SELECT DISTINCT a FROM Account a LEFT JOIN a.jointHolders j WHERE (a.customer.id = :customerId OR j.id = :customerId) AND a.customer.homeBranch.id IN :branchIds")
    Page<Account> findByCustomerOrJointHolderInBranches(
            @Param("customerId") Long customerId, @Param("branchIds") Collection<Long> branchIds, Pageable pageable);
}
