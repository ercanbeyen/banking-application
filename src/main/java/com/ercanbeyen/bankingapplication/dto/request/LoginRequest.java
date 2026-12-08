package com.ercanbeyen.bankingapplication.dto.request;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "Username should not be blank") String username,
        @NotBlank(message = "Password should not be blank") String password) {
//        @NotBlank(message = "Entity type should not be blank") String entity) {

}
