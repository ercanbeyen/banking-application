package com.ercanbeyen.bankingapplication.util;

import com.ercanbeyen.bankingapplication.constant.enums.Entity;
import com.ercanbeyen.bankingapplication.dto.CustomerDto;
import com.ercanbeyen.bankingapplication.dto.StaffDto;
import com.ercanbeyen.bankingapplication.dto.UserDto;
import com.ercanbeyen.bankingapplication.exception.BadRequestException;
import lombok.experimental.UtilityClass;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@UtilityClass
public class UserUtil {
    private final long MINIMUM_AGE = 18;

    public void checkRequest(UserDto request) {
        String entity = Entity.CUSTOMER.getValue();

        if (ChronoUnit.YEARS.between(request.getBirthDate(), LocalDate.ofInstant(Instant.now(), ZoneId.systemDefault())) < MINIMUM_AGE) {
            throw new BadRequestException(String.format("%s is not an adult!", entity));
        }

        request.getAddresses().forEach(AddressUtil::checkAddressRequest);
    }

    public CustomerDto buildCustomerFromUser(UserDto requestedUser) {
        CustomerDto requestedCustomer = new CustomerDto();

        requestedCustomer.setName(requestedUser.getName());
        requestedCustomer.setSurname(requestedUser.getSurname());
        requestedCustomer.setNationalId(requestedUser.getNationalId());
        requestedCustomer.setPhoneNumber(requestedUser.getPhoneNumber());
        requestedCustomer.setEmail(requestedUser.getEmail());
        requestedCustomer.setGender(requestedUser.getGender());
        requestedCustomer.setJobTitle(requestedCustomer.getJobTitle());
        requestedCustomer.setBirthDate(requestedUser.getBirthDate());
        requestedCustomer.setAddresses(requestedUser.getAddresses());

        return requestedCustomer;
    }

    public StaffDto buildStaffFromUser(UserDto requestedUser) {
        StaffDto requestedStaff = new StaffDto();

        requestedStaff.setName(requestedUser.getName());
        requestedStaff.setSurname(requestedUser.getSurname());
        requestedStaff.setNationalId(requestedUser.getNationalId());
        requestedStaff.setPhoneNumber(requestedUser.getPhoneNumber());
        requestedStaff.setEmail(requestedUser.getEmail());
        requestedStaff.setGender(requestedUser.getGender());
        requestedStaff.setJobTitle(requestedStaff.getJobTitle());
        requestedStaff.setBirthDate(requestedUser.getBirthDate());
        requestedStaff.setAddresses(requestedUser.getAddresses());

        return requestedStaff;
    }

    public String generateRandomUUID() {
        return UUID.randomUUID().toString();
    }
}
