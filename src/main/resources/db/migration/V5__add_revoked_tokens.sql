-- Sessions closed by a logout, kept until their token would have expired anyway.
create table revoked_tokens (
    token_hash text primary key,
    user_id    uuid        not null references users (id) on delete cascade,
    expires_at timestamptz not null
);
create index revoked_tokens_user_idx on revoked_tokens (user_id);
