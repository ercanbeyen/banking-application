package com.ercanbeyen.bankingapplication.dto.option;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

@EqualsAndHashCode(callSuper = true)
@Data
public abstract sealed class UserFilteringOption extends BaseFilteringOption permits CustomerFilteringOption, StaffFilteringOption {
    private LocalDate birthDate;
}
