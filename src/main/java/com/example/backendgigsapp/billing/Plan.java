package com.example.backendgigsapp.billing;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * What can be bought. The amounts are the reference for the website and for StripeSetup, which creates the prices:
 * run it again after changing one.
 */
public enum Plan {
    MONTHLY("gigs_premium_monthly", 199, "month"),
    YEARLY("gigs_premium_yearly", 1199, "year");

    /** The same amount is asked in each of them. */
    public static final List<String> CURRENCIES = List.of("EUR", "USD", "GBP");

    private final String lookupKey;
    private final long amount;
    private final String interval;

    Plan(String lookupKey, long amount, String interval) {
        this.lookupKey = lookupKey;
        this.amount = amount;
        this.interval = interval;
    }

    /** Name of the price in Stripe, the same in test and live modes, unlike its ID. */
    public String lookupKey() {
        return lookupKey;
    }

    /** In cents or pence. */
    public long amount() {
        return amount;
    }

    /** "month" or "year", as Stripe writes them. */
    public String interval() {
        return interval;
    }

    public static Optional<Plan> ofInterval(String interval) {
        return Arrays.stream(values()).filter(plan -> plan.interval.equals(interval)).findFirst();
    }
}
