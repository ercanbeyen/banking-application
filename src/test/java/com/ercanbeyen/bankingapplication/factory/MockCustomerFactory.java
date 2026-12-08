package com.ercanbeyen.bankingapplication.factory;

import com.ercanbeyen.bankingapplication.constant.enums.Gender;
import com.ercanbeyen.bankingapplication.dto.CustomerDto;
import com.ercanbeyen.bankingapplication.entity.Agreement;
import com.ercanbeyen.bankingapplication.entity.CashFlowCalendar;
import com.ercanbeyen.bankingapplication.entity.Customer;
import com.ercanbeyen.bankingapplication.entity.CustomerAgreement;
import com.ercanbeyen.bankingapplication.util.UserUtil;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class MockCustomerFactory {
    private MockCustomerFactory() {}

    public static List<Customer> generateMockCustomers() {
        List<CashFlowCalendar> cashFlowCalendars = MockCashFlowCalendarFactory.generateMockCashFlowCalendars();
        Agreement agreement = MockAgreementFactory.getMockAgreement();

        CustomerAgreement customerAgreement = new CustomerAgreement();
        customerAgreement.setId(UserUtil.generateRandomUUID());
        customerAgreement.setAgreement(agreement);
        customerAgreement.setApprovedAt(Instant.now());

        List<Customer> customers = new ArrayList<>();
        List<CustomerDto> requests = generateMockCustomerDtos();

        addCustomerToList(requests.getFirst(), cashFlowCalendars.getFirst(), Set.of(customerAgreement), customers);
        addCustomerToList(requests.get(1), cashFlowCalendars.get(1), Set.of(customerAgreement), customers);
        addCustomerToList(requests.getLast(), cashFlowCalendars.getLast(), Set.of(customerAgreement), customers);

        return customers;
    }

    public static List<CustomerDto> generateMockCustomerDtos() {
        CustomerDto customerDto1 = createCustomerDto(
                1,
                "Test-Name1",
                "Test-Surname1",
                "12345678911",
                "test1@email.com",
                "+905328465701",
                Gender.MALE,
                LocalDate.of(1980, Month.AUGUST, 7)
        );

        CustomerDto customerDto2 = createCustomerDto(
                2,
                "Test-Name2",
                "Test-Surname2",
                "12345678912",
                "test2@email.com",
                "+905328465702",
                Gender.FEMALE,
                LocalDate.of(1985, Month.NOVEMBER, 15)
        );

        CustomerDto customerDto3 = createCustomerDto(
                3,
                "Test-Name3",
                "Test-Surname3",
                "12345678913",
                "test3@email.com",
                "+905328465703",
                Gender.MALE,
                LocalDate.of(1993, Month.FEBRUARY, 20)
        );

        return List.of(customerDto1, customerDto2, customerDto3);
    }

    private static CustomerDto createCustomerDto(Integer id, String name, String surname, String nationalId, String email, String phoneNumber, Gender gender, LocalDate birthDate) {
        CustomerDto customerDto = new CustomerDto();
        customerDto.setId(id);
        customerDto.setName(name);
        customerDto.setSurname(surname);
        customerDto.setNationalId(nationalId);
        customerDto.setEmail(email);
        customerDto.setPhoneNumber(phoneNumber);
        customerDto.setGender(gender);
        customerDto.setBirthDate(birthDate);
        customerDto.setAddresses(new ArrayList<>());

        return customerDto;
    }

    private static void addCustomerToList(CustomerDto request, CashFlowCalendar cashFlowCalendar, Set<CustomerAgreement> agreements, List<Customer> customers) {
        Customer customer = new Customer();
        customer.setId(request.getId());
        customer.setName(request.getName());
        customer.setSurname(request.getSurname());
        customer.setNationalId(request.getNationalId());
        customer.setEmail(request.getEmail());
        customer.setPhoneNumber(request.getPhoneNumber());
        customer.setGender(request.getGender());
        customer.setBirthDate(request.getBirthDate());
        customer.setAddresses(request.getAddresses());
        customer.setCashFlowCalendar(cashFlowCalendar);
        customer.setAgreements(agreements);

        customers.add(customer);
    }
}
