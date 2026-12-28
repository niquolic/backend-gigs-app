package com.example.backendgigsapp.request;

import com.example.backendgigsapp.billing.Plan;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** The amount is never part of the request: it comes from the plan. */
public record CheckoutRequest(
        @NotNull(message = "Plan is required")
        Plan plan,

        // Same list as Plan.CURRENCIES.
        @NotNull(message = "Currency is required")
        @Pattern(regexp = "^(EUR|USD|GBP)$", message = "Unknown currency")
        String currency
) {
}
