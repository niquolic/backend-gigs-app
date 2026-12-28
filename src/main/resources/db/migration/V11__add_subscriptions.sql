-- Customer in Stripe, and a copy of their subscription. Stripe is the reference: this copy is written again from
-- there at each change (SubscriptionService). No payment detail is kept here.
create table subscriptions (
    user_id            uuid primary key references users (id) on delete cascade,
    customer_id        text not null unique,
    -- Null until the first payment.
    status             text,
    plan               text check (plan in ('MONTHLY', 'YEARLY')),
    currency           text check (currency ~ '^[A-Z]{3}$'),
    current_period_end timestamptz,
    -- Set when the subscription was cancelled but is paid until that day.
    ends_at            timestamptz,
    -- When this copy was asked for: an older answer never replaces a newer one.
    synced_at          timestamptz
);
