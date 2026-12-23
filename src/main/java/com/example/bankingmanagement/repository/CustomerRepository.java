package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.Customer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Collection;
import java.util.Optional;
import java.util.List;


@Repository
public interface CustomerRepository extends JpaRepository<Customer, Long> 
{
    //Custom query - we'll neeed this for login/lookup by email later
    Optional<Customer> findByEmail(String email);
    
    //Custom query - useful for checking duplicate PAN before creating a customer
    Optional<Customer> findByPanNumber(String panNumber);

    Optional<Customer> findByPhone(String phone);

    Page<Customer> findByHomeBranchIdIn(Collection<Long> branchIds, Pageable pageable);
    boolean existsByIdAndHomeBranchIdIn(Long id, Collection<Long> branchIds);
    long countByHomeBranchId(Long branchId);
    long countByHomeBranchIdIn(Collection<Long> branchIds);
}
