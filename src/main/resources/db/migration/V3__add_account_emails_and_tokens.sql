-- "email" is always a confirmed address. A new address waits in "pending_email" until its link is used,
-- so nobody can block an address that is not theirs.
alter table users
    add column email           text,
    add column pending_email   text,
    -- Raised to close every open session, for example after a password reset.
    add column session_version int not null default 0;
create unique index users_email_key on users (lower(email));

-- Links sent by email. Only a hash is stored: reading this table does not give access to an account.
create table account_tokens (
    token_hash text primary key,
    user_id    uuid        not null references users (id) on delete cascade,
    purpose    text        not null check (purpose in ('CONFIRM_EMAIL', 'RESET_PASSWORD')),
    -- Address the link was sent to: it only proves the ownership of that one.
    email      text        not null,
    expires_at timestamptz not null
);
create index account_tokens_user_idx on account_tokens (user_id);
