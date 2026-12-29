package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.billing.Plan;
import com.example.backendgigsapp.billing.SubscriptionState;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@Repository
public class SubscriptionRepository {

    private final JdbcClient jdbcClient;

    public SubscriptionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public Optional<String> findCustomer(UUID userId) {
        return jdbcClient.sql("select customer_id from subscriptions where user_id = :userId")
                .param("userId", userId).query(String.class).optional();
    }

    public Optional<UUID> findUser(String customerId) {
        return jdbcClient.sql("select user_id from subscriptions where customer_id = :customerId")
                .param("customerId", customerId).query(UUID.class).optional();
    }

    /** Returns the customer to use: another request may have saved one first. */
    public String saveCustomer(UUID userId, String customerId) {
        jdbcClient.sql("""
                        insert into subscriptions (user_id, customer_id) values (:userId, :customerId)
                        on conflict (user_id) do nothing
                        """)
                .param("userId", userId).param("customerId", customerId).update();
        return findCustomer(userId).orElseThrow();
    }

    public void forgetCustomer(UUID userId, String customerId) {
        jdbcClient.sql("delete from subscriptions where user_id = :userId and customer_id = :customerId")
                .param("userId", userId).param("customerId", customerId).update();
    }

    public SubscriptionState find(UUID userId) {
        return jdbcClient.sql("""
                        select status, plan, amount, currency, started_at, current_period_end, ends_at
                        from subscriptions where user_id = :userId
                        """)
                .param("userId", userId)
                .query((row, index) -> new SubscriptionState(row.getString("status"),
                        row.getString("plan") == null ? null : Plan.valueOf(row.getString("plan")),
                        row.getObject("amount", Long.class), row.getString("currency"), instant(row, "started_at"),
                        instant(row, "current_period_end"), instant(row, "ends_at")))
                .optional().orElse(SubscriptionState.NONE);
    }

    /** Whether the user has what the subscription opens. */
    public boolean hasAccess(UUID userId) {
        return find(userId).givesAccess(Instant.now());
    }

    /** Ignored when a later request was already answered. */
    public void save(String customerId, SubscriptionState state, Instant askedAt) {
        jdbcClient.sql("""
                        update subscriptions
                        set status = :status, plan = :plan, amount = :amount, currency = :currency,
                            started_at = :startedAt,
                            current_period_end = :periodEnd, ends_at = :endsAt, synced_at = :askedAt
                        where customer_id = :customerId and (synced_at is null or synced_at <= :askedAt)
                        """)
                .param("customerId", customerId)
                .param("status", state.status())
                .param("plan", state.plan() == null ? null : state.plan().name())
                .param("currency", state.currency())
                .param("amount", state.amount())
                .param("startedAt", timestamp(state.startedAt()))
                .param("periodEnd", timestamp(state.currentPeriodEnd()))
                .param("endsAt", timestamp(state.endsAt()))
                .param("askedAt", timestamp(askedAt))
                .update();
    }

    /** Whether the purchase still had to be confirmed by email. Only one caller gets true. */
    public boolean markConfirmed(String customerId, String subscriptionId) {
        return jdbcClient.sql("""
                        update subscriptions set confirmed_subscription = :subscriptionId
                        where customer_id = :customerId and confirmed_subscription is distinct from :subscriptionId
                        """)
                .param("customerId", customerId).param("subscriptionId", subscriptionId).update() == 1;
    }

    /** Whether the customer was told that this period will renew. */
    public boolean isReminded(String customerId, Instant periodEnd) {
        return jdbcClient.sql("""
                        select exists (select 1 from subscriptions
                                       where customer_id = :customerId and reminded_period_end = :periodEnd)
                        """)
                .param("customerId", customerId).param("periodEnd", timestamp(periodEnd))
                .query(Boolean.class).single();
    }

    public void markReminded(String customerId, Instant periodEnd) {
        jdbcClient.sql("update subscriptions set reminded_period_end = :periodEnd where customer_id = :customerId")
                .param("customerId", customerId).param("periodEnd", timestamp(periodEnd)).update();
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        OffsetDateTime value = row.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static OffsetDateTime timestamp(Instant value) {
        return value == null ? null : value.atOffset(ZoneOffset.UTC);
    }
}
