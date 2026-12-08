package com.ercanbeyen.bankingapplication.controller;

import com.ercanbeyen.bankingapplication.constant.enums.UserType;
import com.ercanbeyen.bankingapplication.dto.UserDto;
import com.ercanbeyen.bankingapplication.dto.request.RegistrationRequest;
import com.ercanbeyen.bankingapplication.dto.response.MessageResponse;
import com.ercanbeyen.bankingapplication.service.AuthService;
import com.ercanbeyen.bankingapplication.service.EmailService;
import com.ercanbeyen.bankingapplication.util.UserUtil;
import com.ercanbeyen.bankingapplication.util.EmailUtil;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.function.BiFunction;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/registrations")
@SecurityRequirement(name = "Bearer Authentication")
public class RegistrationController {
    private static final String EMAIL_SUBJECT = "%s Registration";
    private static final String SUCCESS_MESSAGE = "%s successfully registered!";

    private final AuthService authService;
    private final EmailService emailService;

    @PermitAll
    @PostMapping("/customer")
    public ResponseEntity<MessageResponse<String>> registerCustomer(@RequestBody @Valid RegistrationRequest request) {
        UserDto requestedUser = request.userDto();
        UserType userType = UserType.CUSTOMER;

        EmailUtil.checkEmail(requestedUser.getEmail(), userType);
        UserUtil.checkRequest(requestedUser);

        authService.registerUser(request, userType);

        emailService.sendEmail(
                null,
                requestedUser.getEmail(),
                String.format(EMAIL_SUBJECT, userType),
                EmailUtil.getWelcomeContent(requestedUser.getFullName())
        );

        MessageResponse<String> response = new MessageResponse<>(generateText.apply(userType, SUCCESS_MESSAGE));
        return ResponseEntity.ok(response);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/staff")
    public ResponseEntity<MessageResponse<String>> registerStaff(@RequestBody @Valid RegistrationRequest request) {
        UserDto requestedUser = request.userDto();
        UserType userType = UserType.STAFF;

        EmailUtil.checkEmail(requestedUser.getEmail(), userType);
        UserUtil.checkRequest(requestedUser);

        authService.registerUser(request, userType);

        emailService.sendEmail(
                null,
                requestedUser.getEmail(),
                generateText.apply(userType, EMAIL_SUBJECT),
                EmailUtil.getWelcomeContent(requestedUser.getFullName())
        );

        MessageResponse<String> response = new MessageResponse<>(generateText.apply(userType, SUCCESS_MESSAGE));
        return ResponseEntity.ok(response);
    }

    private static final BiFunction<UserType, String, String> generateText = (userType, text) -> String.format(text, userType.getValue());
}
