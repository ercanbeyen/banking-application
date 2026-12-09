package com.ercanbeyen.bankingapplication.service.impl;

import com.ercanbeyen.bankingapplication.constant.enums.ERole;
import com.ercanbeyen.bankingapplication.constant.enums.Entity;
import com.ercanbeyen.bankingapplication.constant.enums.UserType;
import com.ercanbeyen.bankingapplication.constant.message.ResponseMessage;
import com.ercanbeyen.bankingapplication.dto.*;
import com.ercanbeyen.bankingapplication.dto.request.PasswordValidationRequest;
import com.ercanbeyen.bankingapplication.dto.request.UpdatePasswordRequest;
import com.ercanbeyen.bankingapplication.entity.UserCredentials;
import com.ercanbeyen.bankingapplication.exception.ResourceNotFoundException;
import com.ercanbeyen.bankingapplication.security.config.SystemAdminProperties;
import com.ercanbeyen.bankingapplication.security.util.JwtUtil;
import com.ercanbeyen.bankingapplication.constant.message.LogMessage;
import com.ercanbeyen.bankingapplication.dto.request.LoginRequest;
import com.ercanbeyen.bankingapplication.dto.request.RegistrationRequest;
import com.ercanbeyen.bankingapplication.exception.BadRequestException;
import com.ercanbeyen.bankingapplication.exception.ResourceConflictException;
import com.ercanbeyen.bankingapplication.security.service.JwtService;
import com.ercanbeyen.bankingapplication.security.util.UserDetailsUtil;
import com.ercanbeyen.bankingapplication.service.*;
import com.ercanbeyen.bankingapplication.util.AuthUtil;
import com.ercanbeyen.bankingapplication.util.LoggingUtil;
import com.ercanbeyen.bankingapplication.util.UserUtil;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;

@Service
@Slf4j
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final AuthenticationManager authenticationManager;
    private final CustomerService customerService;
    private final StaffService staffService;
    private final UserCredentialsService userCredentialsService;
    private final UserDetailsService userDetailsService;
    private final RefreshTokenService refreshTokenService;
    private final IncorrectLoginAttemptService incorrectLoginAttemptService;
    private final JwtService jwtService;
    private final UserRevocationService userRevocationService;
    private final PasswordEncoder passwordEncoder;
    private final SystemAdminProperties systemAdminProperties;

    @Override
    public void loginUser(LoginRequest request) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        String username = request.username();
        UserCredentials userCredentials = userCredentialsService.findByUsername(username);
        userCredentialsService.checkLockStatus(userCredentials);

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            username,
                            request.password()
                    )
            );

            SecurityContextHolder.getContext().setAuthentication(authentication);
            userCredentialsService.loginSucceeded(username);
        } catch (BadCredentialsException exception) {
            log.error("{}!", Entity.INCORRECT_LOGIN_ATTEMPT.getValue());

            userCredentialsService.loginFailed(username);

            if (!userCredentials.isAccountNonLocked()) {
                userRevocationService.revokeAllTokensForUser(userCredentials.getUsername());
                refreshTokenService.revokeAllRefreshTokens(userCredentials.getUsername());
            }

            IncorrectLoginAttemptDto incorrectLoginAttemptRequest = new IncorrectLoginAttemptDto(username, Instant.now());
            incorrectLoginAttemptService.createIncorrectLoginAttempt(incorrectLoginAttemptRequest);

            throw exception;
        }
    }

    @Override
    public Map<String, String> generateTokens(String username) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        userCredentialsService.loginSucceeded(username);
        UserDetails userDetails = userDetailsService.loadUserByUsername(username);

        Map<String, String> tokens = jwtService.generateTokens(userDetails);

        refreshTokenService.revokeAllRefreshTokens(username);
        refreshTokenService.createRefreshToken(tokens.get(JwtUtil.Header.REFRESH_TOKEN_HEADER));

        return tokens;
    }

    @Transactional
    @Override
    public void registerUser(RegistrationRequest request, UserType userType) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        UserDto requestedUser = request.userDto();
        String username = requestedUser.getNationalId();
        String password = request.password();

        if (userCredentialsService.existsByUsername(username)) {
            log.error(LogMessage.RESOURCE_NOT_UNIQUE, Entity.USER_CREDENTIALS.getValue());
            throw new ResourceConflictException("User has already registered!");
        }

        PasswordValidationRequest passwordValidationRequest = new PasswordValidationRequest(password, username, requestedUser.getPhoneNumber(), requestedUser.getBirthDate());
        validatePassword(passwordValidationRequest);

        int id;
        Set<String> roles;

        if (userType == UserType.STAFF) {
            StaffDto requestedStaff = UserUtil.buildStaffFromUser(requestedUser);
            StaffDto staffDto = staffService.createUser(requestedStaff);
            id = username.equals(systemAdminProperties.getUsername()) ? systemAdminProperties.getUserId() : staffDto.getId();
            roles = request.roles();
        } else {
            CustomerDto requestedCustomer = UserUtil.buildCustomerFromUser(requestedUser);
            CustomerDto registeredCustomer = customerService.createUser(requestedCustomer);
            id = registeredCustomer.getId();
            roles = Set.of(ERole.USER.toString());
        }

        UserCredentialsDto userCredentialRequest = new UserCredentialsDto(
                username,
                id,
                password,
                AuthUtil.getDefaultPasswordRenewalPeriod(),
                roles
        );

        userCredentialsService.createUserCredentials(userCredentialRequest);
    }

    @Override
    public Map<String, String> refreshToken(String token) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        String username;

        try {
            username = jwtService.extractSubject(token);
        } catch (Exception exception) {
            log.error(LogMessage.EXCEPTION, exception.getMessage());
            throw new BadRequestException("Invalid " + Entity.REFRESH_TOKEN.getValue() + "!");
        }

        refreshTokenService.verifyExpiration(token);
        refreshTokenService.revokeAllRefreshTokens(username);

        Map<String, String> tokens = jwtService.generateTokens(userDetailsService.loadUserByUsername(username));
        refreshTokenService.createRefreshToken(tokens.get(JwtUtil.Header.REFRESH_TOKEN_HEADER));

        return tokens;
    }

    @Override
    public Set<String> getRoles(String username) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        return UserDetailsUtil.getRoles(userDetailsService.loadUserByUsername(username));
    }

    @Transactional
    @Override
    public void updateRoles(String username, Set<String> roles) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        userCredentialsService.updateRoles(username, roles);
        refreshTokenService.revokeAllRefreshTokens(username);
    }

    @Override
    public void updatePassword(String username, UpdatePasswordRequest request) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        UserDetails userDetails = userDetailsService.loadUserByUsername(username);
        String newPassword = request.newPassword();

        if (passwordEncoder.matches(newPassword, userDetails.getPassword())) {
            throw new BadRequestException(ResponseMessage.PASSWORD_SHOULD_BE_DIFFERENT);
        }

        UserDto userDto;

        try {
            userDto = customerService.getCustomerByNationalId(username);
        } catch (ResourceNotFoundException _) {
            log.info("User is {}", Entity.STAFF.getValue().toLowerCase());
            userDto = staffService.getStaffByNationalId(username);
        }

        PasswordValidationRequest passwordValidationRequest = new PasswordValidationRequest(newPassword, username, userDto.getPhoneNumber(), userDto.getBirthDate());
        validatePassword(passwordValidationRequest);

        userCredentialsService.updatePassword(username, request);
        refreshTokenService.revokeAllRefreshTokens(username);
    }

    @Override
    public List<IncorrectLoginAttemptDto> getIncorrectLoginAttempts(String username) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        return incorrectLoginAttemptService.getIncorrectLoginAttempts(username);
    }

    private void validatePassword(PasswordValidationRequest request) {
        String password = request.password();

        if (request.phoneNumber().contains(password)) {
            throw new BadRequestException("Password should not contain phone number!");
        }

        if (request.nationalId().contains(password)) {
            throw new BadRequestException("Password should not contain national id!");
        }

        checkBirthDate(password, request.birthDate());
    }

    private static void checkBirthDate(String password, LocalDate birthDate) {
        IntFunction<String> formatLocalDateValue = localDateValue -> {
            if (localDateValue < 10) {
                return "0" + localDateValue;
            } else {
                return String.valueOf(localDateValue);
            }
        };

        String year = formatLocalDateValue.apply(birthDate.getYear());
        String month = formatLocalDateValue.apply(birthDate.getMonthValue());
        String day = formatLocalDateValue.apply(birthDate.getDayOfMonth());

        List<String> birthDateCombinations = List.of(
                /* year & month combinations */
                year + month,
                month + year,
                /* month & day combinations */
                month + day,
                day + month,
                /* year & day combinations */
                year + day,
                day + year
        );

        if (birthDateCombinations.contains(password)) {
            throw new BadRequestException("Password should not contain birth date!");
        }
    }
}
