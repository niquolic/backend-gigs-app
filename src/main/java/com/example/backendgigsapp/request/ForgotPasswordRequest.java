package com.example.backendgigsapp.request;

import jakarta.validation.constraints.NotNull;

public record ForgotPasswordRequest(
        @NotNull(message = "Email is required")
        @EmailAddress
        String email
) {
}
