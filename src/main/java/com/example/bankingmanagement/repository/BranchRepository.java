package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.Branch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface BranchRepository extends JpaRepository<Branch, Long> {
    List<Branch> findAllByOrderByNameAsc();
    List<Branch> findByActiveTrueOrderByNameAsc();
    Optional<Branch> findByIfscCode(String ifscCode);
    Optional<Branch> findByNameIgnoreCase(String name);

    /** The branch every customer and employee started in when branches were added. */
    Optional<Branch> findFirstByOrderByIdAsc();

    @Query("SELECT b.id FROM Branch b")
    Set<Long> findAllIds();
}
