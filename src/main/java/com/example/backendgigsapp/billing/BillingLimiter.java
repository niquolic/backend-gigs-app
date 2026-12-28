package com.example.backendgigsapp.billing;

import com.example.backendgigsapp.security.RateLimiter;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Counts what each user asks to Stripe: its own limit is shared by the whole application. */
@Component
public class BillingLimiter extends RateLimiter {

    private static final int MAX_REQUESTS = 30;

    public BillingLimiter() {
        super(MAX_REQUESTS, Duration.ofMinutes(5));
    }
}
