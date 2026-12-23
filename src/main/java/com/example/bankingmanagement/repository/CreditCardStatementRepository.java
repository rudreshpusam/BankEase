package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.CreditCardStatement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface CreditCardStatementRepository extends JpaRepository<CreditCardStatement, Long> {
    Page<CreditCardStatement> findByCreditCardIdOrderByStatementDateDesc(Long creditCardId, Pageable pageable);
    List<CreditCardStatement> findByCreditCardIdAndPaidFalse(Long creditCardId);
    List<CreditCardStatement> findByPaidFalseAndLateFeeAppliedFalseAndDueDateBefore(LocalDate date);
}
