package com.example.backendgigsapp.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Both secrets are empty until Stripe is set up. */
@ConfigurationProperties("billing")
public record BillingProperties(String secretKey, String webhookSecret, String apiBase) {

    public boolean isEnabled() {
        return !secretKey.isBlank();
    }

    /** Records print their values: secrets must not reach the logs. */
    @Override
    public String toString() {
        return "BillingProperties[enabled=" + isEnabled() + "]";
    }
}
