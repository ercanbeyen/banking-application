package com.ercanbeyen.bankingapplication.dto;

import java.util.Set;

public record UserCredentialsDto(String username, Integer userId, String password, Integer passwordRenewalPeriod, Set<String> roles) {

}
