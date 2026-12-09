package com.ercanbeyen.bankingapplication.controller;

import com.ercanbeyen.bankingapplication.annotation.RolesRequest;
import com.ercanbeyen.bankingapplication.constant.enums.Entity;
import com.ercanbeyen.bankingapplication.dto.UserDto;
import com.ercanbeyen.bankingapplication.entity.User;
import com.ercanbeyen.bankingapplication.service.*;
import com.ercanbeyen.bankingapplication.util.EmailUtil;
import com.ercanbeyen.bankingapplication.dto.IncorrectLoginAttemptDto;
import com.ercanbeyen.bankingapplication.dto.request.UpdatePasswordRequest;
import com.ercanbeyen.bankingapplication.dto.request.VerifyOtpRequest;
import com.ercanbeyen.bankingapplication.dto.response.LoginResponse;
import com.ercanbeyen.bankingapplication.exception.BadRequestException;
import com.ercanbeyen.bankingapplication.security.util.JwtUtil;
import com.ercanbeyen.bankingapplication.constant.message.ResponseMessage;
import com.ercanbeyen.bankingapplication.dto.request.LoginRequest;
import com.ercanbeyen.bankingapplication.dto.response.MessageResponse;
import com.ercanbeyen.bankingapplication.exception.ResourceNotFoundException;
import com.ercanbeyen.bankingapplication.util.AuthUtil;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.parameters.P;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final CustomerService customerService;
    private final StaffService staffService;
    private final OtpService otpService;
    private final EmailService emailService;

    @PermitAll
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> loginUser(@RequestBody @Valid LoginRequest request) {
        authService.loginUser(request);

        UserDto userDto;

        try {
            userDto = customerService.getCustomerByNationalId(request.username());
        } catch (ResourceNotFoundException _) {
            log.info("The user who logs into the application is a {}", Entity.STAFF.getValue().toLowerCase());
            userDto = staffService.getStaffByNationalId(request.username());
        }

        String email = userDto.getEmail();
        String otp = otpService.generateOtp(email);
        String body = """
                Your verification code for logging into the application: <b>%s</b><br>
                This code is valid for %d minutes.
                """;

        String content = EmailUtil.constructContent(
                null,
                String.format(body, otp, AuthUtil.getOtpValidMinutes()),
                null
        );

        emailService.sendEmail(
                null,
                email,
                "Verification Code (OTP)",
                content
        );

        LoginResponse response = new LoginResponse(
                true,
                email,
                null,
                null,
                "The password is correct. Please enter the OTP code sent to your email address."
        );

        return ResponseEntity.ok(response);
    }

    @PermitAll
    @PostMapping("/verify-login-otp")
    public ResponseEntity<LoginResponse> verifyLoginOtp(@RequestBody VerifyOtpRequest request) {
        String email = request.email();

        if (!otpService.validateOtp(email, request.otp())) {
            throw new BadRequestException("Invalid or expired OTP code!");
        }

        User user = EmailUtil.isEmailInBankDomain(email) ? staffService.findByEmail(email) : customerService.findByEmail(email);
        Map<String, String> tokens = authService.generateTokens(user.getNationalId());

        LoginResponse response = new LoginResponse(
                false,
                email,
                tokens.get(JwtUtil.Header.ACCESS_TOKEN_HEADER),
                tokens.get(JwtUtil.Header.REFRESH_TOKEN_HEADER),
                "Login success! Tokens are generated."
        );

        return ResponseEntity.ok(response);
    }

    @PostMapping("/refresh")
    public ResponseEntity<Void> refreshToken(HttpServletRequest request, HttpServletResponse response) {
        String token = JwtUtil.extractToken(request)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ResponseMessage.NOT_FOUND, Entity.REFRESH_TOKEN.getValue())));

        Map<String, String> tokens = authService.refreshToken(token);
        response.addHeader(JwtUtil.Header.ACCESS_TOKEN_HEADER, tokens.get(JwtUtil.Header.ACCESS_TOKEN_HEADER));
        response.addHeader(JwtUtil.Header.REFRESH_TOKEN_HEADER, tokens.get(JwtUtil.Header.REFRESH_TOKEN_HEADER));

        return ResponseEntity.ok().build();
    }

    @PostAuthorize("hasRole('ADMIN')")
    @GetMapping("/users/{username}/roles")
    public ResponseEntity<Set<String>> getRoles(@PathVariable("username") String username) {
        return ResponseEntity.ok(authService.getRoles(username));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/users/{username}/roles")
    public ResponseEntity<MessageResponse<String>> updateRoles(@PathVariable("username") String username, @RequestBody @RolesRequest Set<String> roles) {
        MessageResponse<String> response;
        String entity = Entity.ROLE.getValue();

        if (!staffService.existsByNationalId(username)) {
            String message;
            HttpStatus httpStatus;

            if (customerService.existsByNationalId(username)) {
                message = entity + "s of " + Entity.CUSTOMER.getValue() + " cannot be updated!";
                httpStatus = HttpStatus.CONFLICT;
            } else {
                message = String.format(ResponseMessage.NOT_FOUND, Entity.STAFF.getValue());
                httpStatus = HttpStatus.NOT_FOUND;
            }

            response = new MessageResponse<>(message);
            return new ResponseEntity<>(response, httpStatus);
        }

        authService.updateRoles(username, roles);
        response = new MessageResponse<>(Entity.ROLE.getValue()+ "s are successfully updated!");
        return ResponseEntity.ok(response);
    }

    @PreAuthorize("hasRole('ADMIN') OR #username == authentication.principal.username")
    @PatchMapping(value = "/users/{username}/password")
    public ResponseEntity<MessageResponse<String>> updatePassword(@PathVariable("username") @P("username") String username, @RequestBody @Valid UpdatePasswordRequest request) {
        AuthUtil.checkUpdatePasswordRequest(request);
        authService.updatePassword(username, request);

        MessageResponse<String> response = new MessageResponse<>(String.format(ResponseMessage.UPDATE_SUCCESS, "Password"));
        return ResponseEntity.ok(response);
    }

    @PostAuthorize("hasAuthority('READ_DATA') OR #username == authentication.principal.username")
    @GetMapping("/users/{username}/incorrect-login-attempts")
    public ResponseEntity<List<IncorrectLoginAttemptDto>> getIncorrectLoginAttempts(@PathVariable("username") @P("username") String username) {
        return ResponseEntity.ok(authService.getIncorrectLoginAttempts(username));
    }
}
