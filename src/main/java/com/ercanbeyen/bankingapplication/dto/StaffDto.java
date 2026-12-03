package com.ercanbeyen.bankingapplication.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

@EqualsAndHashCode(callSuper = true)
@Data
public non-sealed class StaffDto extends UserDto {
    private String title;
}
