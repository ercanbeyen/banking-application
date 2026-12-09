package com.ercanbeyen.bankingapplication.repository;

import com.ercanbeyen.bankingapplication.entity.Staff;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface StaffRepository extends UserRepository<Staff> {
    Optional<Staff> findByNationalId(String nationalId);
    Optional<Staff> findByEmail(String email);
    boolean existsByNationalId(String nationalId);
}
