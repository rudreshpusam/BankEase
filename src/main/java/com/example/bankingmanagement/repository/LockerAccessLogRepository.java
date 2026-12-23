package com.example.bankingmanagement.repository;

import com.example.bankingmanagement.model.LockerAccessLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LockerAccessLogRepository extends JpaRepository<LockerAccessLog, Long> {
    List<LockerAccessLog> findByLockerIdOrderByAccessedAtDesc(Long lockerId);
}
