package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.Role;
import com.example.bankingmanagement.model.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.bankingmanagement.model.Designation;
import java.util.List;
import java.util.Collection;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    Optional<User> findByCustomerId(Long customerId);
    Page<User> findByRole(Role role, Pageable pageable);
    long countByRole(Role role);
    long countByRoleAndBranchIdIn(Role role, Collection<Long> branchIds);
    long countByBranchId(Long branchId);
    List<User> findByBranchIdAndDesignationAndActiveTrue(Long branchId, Designation designation);
}
