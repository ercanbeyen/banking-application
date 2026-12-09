package com.ercanbeyen.bankingapplication.dto.option;

import lombok.Data;
import lombok.EqualsAndHashCode;

@EqualsAndHashCode(callSuper = true)
@Data
public non-sealed class StaffFilteringOption extends UserFilteringOption {
    private String title;
}
