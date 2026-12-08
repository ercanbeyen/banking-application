package com.ercanbeyen.bankingapplication.dto.request;

import com.ercanbeyen.bankingapplication.annotation.PasswordRequest;
import com.ercanbeyen.bankingapplication.annotation.RolesRequest;
import com.ercanbeyen.bankingapplication.dto.UserDto;
import jakarta.validation.Valid;

import java.util.Set;

public record RegistrationRequest(
        @Valid UserDto userDto,
        @PasswordRequest String password,
        @RolesRequest Set<String> roles) {

}
