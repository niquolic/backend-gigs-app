package com.example.backendgigsapp.request;

import jakarta.validation.constraints.NotBlank;

public record ChangeLoginRequest(
        @NotBlank(message = "Login is required")
        String login,

        @NotBlank(message = "Password is required")
        String password
) {
}
