package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.Transaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    Optional<Transaction> findByReferenceNumber(String referenceNumber);

    /** Money that came into the account from the given moment on. */
    @Query("SELECT COALESCE(SUM(t.amount), 0) FROM Transaction t WHERE t.targetAccount.id = :accountId AND t.createdAt >= :from AND t.status = com.example.bankingmanagement.model.TransactionStatus.SUCCESS")
    java.math.BigDecimal sumInFrom(@Param("accountId") Long accountId, @Param("from") java.time.LocalDateTime from);

    /** Money that left the account from the given moment on. */
    @Query("SELECT COALESCE(SUM(t.amount), 0) FROM Transaction t WHERE t.sourceAccount.id = :accountId AND t.createdAt >= :from AND t.status = com.example.bankingmanagement.model.TransactionStatus.SUCCESS")
    java.math.BigDecimal sumOutFrom(@Param("accountId") Long accountId, @Param("from") java.time.LocalDateTime from);

    /** Bank credits (no source account) with this kind of description in a period, e.g. a month's savings interest. */
    @Query("SELECT COUNT(t) FROM Transaction t WHERE t.targetAccount.id = :accountId AND t.sourceAccount IS NULL AND t.description LIKE CONCAT(:prefix, '%') AND t.createdAt >= :from AND t.createdAt < :to")
    long countBankCredits(@Param("accountId") Long accountId, @Param("prefix") String prefix,
                          @Param("from") java.time.LocalDateTime from, @Param("to") java.time.LocalDateTime to);

    /** Money that left the customer's accounts since the given time (all channels). */
    @Query("SELECT COALESCE(SUM(t.amount), 0) FROM Transaction t WHERE t.sourceAccount.customer.id = :customerId AND t.createdAt >= :since")
    java.math.BigDecimal sumOutgoingSince(@Param("customerId") Long customerId, @Param("since") java.time.LocalDateTime since);

    @Query("SELECT t FROM Transaction t WHERE t.sourceAccount.id = :accountId OR t.targetAccount.id = :accountId")
    Page<Transaction> findByAccountId(@Param("accountId") Long accountId, Pageable pageable);

    @Query("SELECT t FROM Transaction t WHERE t.sourceAccount.id = :accountId OR t.targetAccount.id = :accountId ORDER BY t.createdAt DESC, t.id DESC")
    List<Transaction> findAllByAccountIdOrderByCreatedAtDesc(@Param("accountId") Long accountId);

    @Query("SELECT t FROM Transaction t WHERE t.sourceAccount.customer.id = :customerId OR t.targetAccount.customer.id = :customerId")
    Page<Transaction> findByCustomerId(@Param("customerId") Long customerId, Pageable pageable);

    /** Transactions that touch at least one of the branches. A transfer between two branches is in both. */
    @Query("SELECT t FROM Transaction t WHERE EXISTS (SELECT 1 FROM Account a WHERE (a = t.sourceAccount OR a = t.targetAccount) AND a.customer.homeBranch.id IN :branchIds)")
    Page<Transaction> findInBranches(@Param("branchIds") Collection<Long> branchIds, Pageable pageable);

    @Query("SELECT COUNT(t) FROM Transaction t WHERE EXISTS (SELECT 1 FROM Account a WHERE (a = t.sourceAccount OR a = t.targetAccount) AND a.customer.homeBranch.id IN :branchIds)")
    long countInBranches(@Param("branchIds") Collection<Long> branchIds);
}
