package com.ercanbeyen.bankingapplication.service;

import com.ercanbeyen.bankingapplication.dto.StaffDto;
import com.ercanbeyen.bankingapplication.dto.option.StaffFilteringOption;

public interface StaffService extends UserService<StaffDto, StaffFilteringOption> {
    StaffDto getStaffByNationalId(String nationalId);
    boolean existsByNationalId(String nationalId);
}
