package com.ercanbeyen.bankingapplication.entity;

import com.ercanbeyen.bankingapplication.embeddable.Address;
import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@EqualsAndHashCode(callSuper = true)
@Getter
@Setter
@Entity
@Table(name = "staffs")
public non-sealed class Staff extends User {
    private String title;
    @ElementCollection
    @CollectionTable(
            name = "staff_addresses",
            joinColumns = @JoinColumn(
                    name = "staff_national_id",
                    referencedColumnName = "national_id"
            )
    )
    private List<Address> addresses;

}
