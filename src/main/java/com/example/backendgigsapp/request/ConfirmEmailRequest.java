package com.example.backendgigsapp.request;

import jakarta.validation.constraints.NotBlank;

public record ConfirmEmailRequest(
        @NotBlank(message = "Token is required")
        String token
) {
}
