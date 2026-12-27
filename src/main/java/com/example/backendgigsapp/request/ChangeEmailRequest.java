package com.example.backendgigsapp.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ChangeEmailRequest(
        @NotNull(message = "Email is required")
        @EmailAddress
        String email,

        @NotBlank(message = "Password is required")
        String password
) {
}
