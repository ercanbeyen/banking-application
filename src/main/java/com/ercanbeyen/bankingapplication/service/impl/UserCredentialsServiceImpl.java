package com.ercanbeyen.bankingapplication.service.impl;

import com.ercanbeyen.bankingapplication.constant.enums.ERole;
import com.ercanbeyen.bankingapplication.constant.enums.Entity;
import com.ercanbeyen.bankingapplication.constant.message.LogMessage;
import com.ercanbeyen.bankingapplication.constant.message.ResponseMessage;
import com.ercanbeyen.bankingapplication.dto.UserCredentialsDto;
import com.ercanbeyen.bankingapplication.dto.request.UpdatePasswordRequest;
import com.ercanbeyen.bankingapplication.entity.Role;
import com.ercanbeyen.bankingapplication.entity.UserCredentials;
import com.ercanbeyen.bankingapplication.exception.ResourceConflictException;
import com.ercanbeyen.bankingapplication.exception.ResourceNotFoundException;
import com.ercanbeyen.bankingapplication.repository.UserCredentialsRepository;
import com.ercanbeyen.bankingapplication.service.RoleService;
import com.ercanbeyen.bankingapplication.service.UserRevocationService;
import com.ercanbeyen.bankingapplication.service.UserCredentialsService;
import com.ercanbeyen.bankingapplication.util.AuthUtil;
import com.ercanbeyen.bankingapplication.util.LoggingUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Queue;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserCredentialsServiceImpl implements UserCredentialsService {
    private final UserCredentialsRepository userCredentialsRepository;
    private final PasswordEncoder passwordEncoder;
    private final RoleService roleService;

    @Override
    public void createUserCredentials(UserCredentialsDto request) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        UserCredentials userCredentials = new UserCredentials();
        userCredentials.setUserId(request.userId());
        userCredentials.setUsername(request.username());

        String password = passwordEncoder.encode(request.password());
        userCredentials.setPassword(password);
        userCredentials.setPasswordUpdatedAt(Instant.now());
        userCredentials.setPasswordRenewalPeriod(request.passwordRenewalPeriod());

        addPasswordToHistory(userCredentials, password);

        Set<Role> roles = getRoles(request.roles());
        userCredentials.setRoles(roles);

        UserCredentials savedUserCredentials = userCredentialsRepository.save(userCredentials);
        log.info(LogMessage.RESOURCE_CREATE_SUCCESS, Entity.USER_CREDENTIALS.getValue(), savedUserCredentials.getId());
    }

    @Override
    public void loginSucceeded(String username) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        userCredentialsRepository.findByUsername(username)
                .ifPresent(userCredentials -> {
                    userCredentials.setFailedAttempt(0);
                    userCredentials.setAccountNonLocked(true);
                    userCredentials.setLockAt(null);

                    userCredentialsRepository.save(userCredentials);
                });
    }

    @Override
    public void loginFailed(String username) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        userCredentialsRepository.findByUsername(username)
                .ifPresent(userCredentials -> {
                    int newAttempts = userCredentials.getFailedAttempt() + 1;
                    userCredentials.setFailedAttempt(newAttempts);

                    if (newAttempts >= AuthUtil.getMaxFailedAttempts()) {
                        userCredentials.setAccountNonLocked(false);
                        userCredentials.setLockAt(LocalDateTime.now(ZoneId.systemDefault()));
                    }

                    userCredentialsRepository.save(userCredentials);
                });
    }

    @Override
    public void checkLockStatus(UserCredentials userCredentials) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        if (userCredentials.isAccountNonLocked()) {
            log.warn("{} has not been locked!", Entity.ACCOUNT.getValue());
            return;
        }

        if (userCredentials.getLockAt() != null) { // Account has been locked before
            LocalDateTime lockExpiryTime = userCredentials.getLockAt().plusMinutes(UserRevocationService.LOCK_TIME_DURATION_MINUTES);

            if (LocalDateTime.now(ZoneId.systemDefault()).isAfter(lockExpiryTime)) { // The lock period has expired, open the account
                userCredentials.setAccountNonLocked(true);
                userCredentials.setFailedAttempt(0);
                userCredentials.setLockAt(null);

                userCredentialsRepository.save(userCredentials);

                return;
            }
        }

        throw new LockedException("Your account has been locked due to too many failed attempts. Duration: " + UserRevocationService.LOCK_TIME_DURATION_MINUTES + " minutes.");
    }

    @Override
    public void updateRoles(String username, Set<String> request) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Set<Role> roles = getRoles(request);
        UserCredentials userCredentials = findByUsername(username);
        userCredentials.setRoles(roles);

        userCredentialsRepository.save(userCredentials);
    }

    @Override
    public void updatePassword(String username, UpdatePasswordRequest request) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        UserCredentials userCredentials = findByUsername(username);
        checkPasswordHistory(request.newPassword(), userCredentials.getPasswordHistory());

        String updatedPassword = passwordEncoder.encode(request.newPassword());
        userCredentials.setPassword(updatedPassword);
        userCredentials.setPasswordUpdatedAt(Instant.now());
        userCredentials.setPasswordRenewalPeriod(request.passwordRenewalPeriod());

        addPasswordToHistory(userCredentials, updatedPassword);

        userCredentialsRepository.save(userCredentials);
    }

    @Override
    public UserCredentials findByUsername(String username) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        return userCredentialsRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ResponseMessage.NOT_FOUND, Entity.USER_CREDENTIALS.getValue())));
    }

    @Override
    public boolean existsByUsername(String username) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        return userCredentialsRepository.existsByUsername(username);
    }

    private void addPasswordToHistory(UserCredentials userCredentials, String password) {
        Queue<String> passwordHistoryQueue = userCredentials.getPasswordHistory();

        if (passwordHistoryQueue.size() >= AuthUtil.getPasswordHistoryMaxSize()) {
            passwordHistoryQueue.poll();
        }

        passwordHistoryQueue.offer(password);
        userCredentials.setPasswordHistory(passwordHistoryQueue);
    }

    private void checkPasswordHistory(String password, Queue<String> passwordHistory) {
        for (String passwordInHistory : passwordHistory) {
            if (passwordEncoder.matches(password, passwordInHistory)) {
                throw new ResourceConflictException(ResponseMessage.PASSWORD_SHOULD_BE_DIFFERENT);
            }
        }
    }

    private Set<Role> getRoles(Set<String> roles) {
        return roles.stream()
                .map(role -> roleService.findByName(ERole.valueOf(role)))
                .collect(Collectors.toSet());
    }
}
