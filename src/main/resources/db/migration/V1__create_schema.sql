-- Uniqueness ignores case: "Nico" and "nico" cannot be two different accounts.
create table users (
    id            uuid primary key,
    login         text        not null,
    password_hash text        not null,
    created_at    timestamptz not null default now()
);
create unique index users_login_key on users (lower(login));

create table user_preferences (
    user_id  uuid primary key references users (id) on delete cascade,
    language text not null check (language ~ '^[a-z]{2}(-[A-Z]{2})?$'),
    currency text not null check (currency ~ '^[A-Z]{3}$')
);

-- Artists and venues are shared by all users. Names are kept exactly as typed for now, so that
-- the statistics match the former database; merging spellings belongs to the shared suggestions.
create table artists (
    id   uuid primary key default gen_random_uuid(),
    name text not null unique
);

-- The API requires the three fields; nulls only exist for old gigs that were saved without them.
create table venues (
    id      uuid primary key default gen_random_uuid(),
    name    text,
    city    text,
    country text,
    unique nulls not distinct (name, city, country)
);

create table gigs (
    id       uuid primary key,
    user_id  uuid not null references users (id) on delete cascade,
    venue_id uuid not null references venues (id),
    gig_date date not null,
    price    numeric(10, 2) check (price >= 0)
);
create index gigs_user_date_idx on gigs (user_id, gig_date desc);
create index gigs_venue_idx on gigs (venue_id);

create table gig_artists (
    gig_id    uuid not null references gigs (id) on delete cascade,
    position  int  not null,
    artist_id uuid not null references artists (id),
    primary key (gig_id, position)
);
create index gig_artists_artist_idx on gig_artists (artist_id);
