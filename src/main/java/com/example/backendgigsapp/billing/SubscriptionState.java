package com.example.backendgigsapp.billing;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/**
 * Subscription of a customer. Everything is null when they never had one. The status is the one of Stripe, and the
 * amount is in cents or pence.
 */
public record SubscriptionState(String status, Plan plan, Long amount, String currency, Instant startedAt,
                                Instant currentPeriodEnd, Instant endsAt) {

    public static final SubscriptionState NONE = new SubscriptionState(null, null, null, null, null, null, null);

    /** A late payment keeps the access while Stripe tries again: it then cancels the subscription by itself. */
    private static final Set<String> PAID = Set.of("active", "trialing", "past_due");

    /** Still there, even when it does not give access: it is managed in the portal, not bought a second time. */
    private static final Set<String> OPEN = Set.of("active", "trialing", "past_due", "unpaid", "paused");

    /** Time left to hear about a renewal. Stripe sends its messages again for three days. */
    private static final Duration RENEWAL_DELAY = Duration.ofDays(3);

    /**
     * The law gives 14 days after the day of the purchase, until the next working day when the last one is on a
     * weekend or a public holiday. The days added here cover every case: a withdrawal is never refused too early.
     */
    private static final Duration WITHDRAWAL_PERIOD = Duration.ofDays(14 + 4);

    public boolean isOpen() {
        return status != null && OPEN.contains(status);
    }

    public boolean givesAccess(Instant now) {
        return status != null && PAID.contains(status)
                && currentPeriodEnd != null && now.isBefore(currentPeriodEnd.plus(RENEWAL_DELAY));
    }

    public boolean canBeWithdrawn(Instant now) {
        return isOpen() && startedAt != null && now.isBefore(startedAt.plus(WITHDRAWAL_PERIOD));
    }
}
