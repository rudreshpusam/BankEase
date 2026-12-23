package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.ChequeLeaf;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChequeLeafRepository extends JpaRepository<ChequeLeaf, Long> {
    Optional<ChequeLeaf> findByChequeNumber(String chequeNumber);
    List<ChequeLeaf> findByChequeBookIdOrderByIdAsc(Long chequeBookId);
}
