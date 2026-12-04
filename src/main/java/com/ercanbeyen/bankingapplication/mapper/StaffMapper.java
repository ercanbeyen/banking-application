package com.ercanbeyen.bankingapplication.mapper;

import com.ercanbeyen.bankingapplication.dto.StaffDto;
import com.ercanbeyen.bankingapplication.entity.Staff;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface StaffMapper {
    StaffDto entityToDto(Staff staff);
    Staff dtoToEntity(StaffDto staffDto);
}
