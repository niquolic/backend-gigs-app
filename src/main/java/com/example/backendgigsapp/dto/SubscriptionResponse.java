package com.example.backendgigsapp.dto;

import com.example.backendgigsapp.billing.Plan;

import java.time.Instant;
import java.util.List;

/**
 * available: whether a subscription can be bought here. premium: whether the user has access to what it opens.
 * current is null without an open subscription.
 */
public record SubscriptionResponse(boolean available, boolean premium, List<Offer> offers, List<String> currencies,
                                   Current current) {

    /** The amount is in cents or pence, and the same in every currency. */
    public record Offer(Plan plan, long amount) {
    }

    /** endsAt is null while the subscription renews itself. The amount is the one this user pays. */
    public record Current(Plan plan, Long amount, String currency, String status, Instant renewsAt, Instant endsAt,
                          boolean withdrawable) {
    }
}
