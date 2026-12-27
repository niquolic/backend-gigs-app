package com.example.backendgigsapp.email;

import com.example.backendgigsapp.config.AccountProperties;
import com.example.backendgigsapp.security.RateLimiter;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Counts the requested emails of each address. */
@Component
public class EmailLimiter extends RateLimiter {

    public EmailLimiter(AccountProperties properties) {
        super(properties.maxEmailsPerHour(), Duration.ofHours(1));
    }
}
