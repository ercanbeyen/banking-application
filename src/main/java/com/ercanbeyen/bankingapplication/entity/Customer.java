package com.ercanbeyen.bankingapplication.entity;

import com.ercanbeyen.bankingapplication.embeddable.Address;
import com.ercanbeyen.bankingapplication.embeddable.RegisteredRecipient;
import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

import java.util.*;

@EqualsAndHashCode(callSuper = true)
@Getter
@Setter
@Entity
@Table(name = "customers")
public non-sealed class Customer extends User {
    @ElementCollection
    @CollectionTable(
            name = "customer_registered_recipients",
            joinColumns = @JoinColumn(
                    name = "customer_national_id",
                    referencedColumnName = "national_id"
            )
    )
    private List<RegisteredRecipient> registeredRecipients;
    @OneToMany(mappedBy = "customer", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    private Set<CustomerAgreement> agreements = new HashSet<>();
    @SQLRestriction("closed_at IS NULL")
    @OneToMany(mappedBy = "customer", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Account> accounts = new ArrayList<>();
    @OneToMany(mappedBy = "customer", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Notification> notifications = new ArrayList<>();
    @OneToOne(cascade = CascadeType.REMOVE)
    private CashFlowCalendar cashFlowCalendar;
    @OneToMany(mappedBy = "customer", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    private List<BranchOrder> branchOrders;
    @ElementCollection
    @CollectionTable(
            name = "customer_addresses",
            joinColumns = @JoinColumn(
                    name = "customer_national_id",
                    referencedColumnName = "national_id"
            )
    )
    protected List<Address> addresses;
}
