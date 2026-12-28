-- What the cancellation, the withdrawal and the emails need to know about the subscription.
alter table subscriptions
    -- Price really paid, in cents or pence: a former subscriber keeps their price when the offer changes.
    add column amount bigint,
    -- Start of the 14 days to withdraw.
    add column started_at timestamptz,
    -- Subscription whose purchase was confirmed by email, so that it is sent once.
    add column confirmed_subscription text,
    -- End of the yearly period whose renewal was announced by email.
    add column reminded_period_end timestamptz;
