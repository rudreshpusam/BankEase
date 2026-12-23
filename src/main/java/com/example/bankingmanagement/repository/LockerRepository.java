package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.Locker;
import com.example.bankingmanagement.model.LockerStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

@Repository
public interface LockerRepository extends JpaRepository<Locker, Long> {
    Optional<Locker> findByLockerNumber(String lockerNumber);
    Page<Locker> findByCustomerIdOrderByCreatedAtDesc(Long customerId, Pageable pageable);
    Page<Locker> findByStatusAndCustomerHomeBranchIdInOrderBySurrenderRequestedAtAsc(
            LockerStatus status, Collection<Long> branchIds, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Locker l WHERE l.lockerNumber = :lockerNumber")
    Optional<Locker> findByLockerNumberForUpdate(@Param("lockerNumber") String lockerNumber);
    Page<Locker> findByCustomerHomeBranchIdInOrderByCreatedAtDesc(Collection<Long> branchIds, Pageable pageable);
}
