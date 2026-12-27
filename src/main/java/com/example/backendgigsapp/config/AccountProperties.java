package com.example.backendgigsapp.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("accounts")
public record AccountProperties(
        String mailFrom,
        String webUrl,
        Duration confirmationLifetime,
        Duration resetLifetime,
        Duration forgotPasswordDuration,
        int maxEmailsPerHour,
        int maxPasswordAttempts,
        Duration passwordAttemptsWindow
) {
}
