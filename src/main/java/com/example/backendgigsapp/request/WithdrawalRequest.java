package com.example.backendgigsapp.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** What the law lets us ask: who withdraws, and where to send the receipt. The contract is the one of the session. */
public record WithdrawalRequest(
        // On one line: it is copied in the receipt.
        @NotBlank(message = "Name is required")
        @Size(max = 100, message = "Name is too long")
        @Pattern(regexp = "[^\\p{Cntrl}]*", message = "Invalid name")
        String name,

        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email")
        @Size(max = 254, message = "Email is too long")
        String email
) {
}
