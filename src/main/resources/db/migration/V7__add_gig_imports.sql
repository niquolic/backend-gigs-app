-- Gigs added together from a file, so that the import can be cancelled. The ID is chosen by the client:
-- sending the same import twice, for example after a network failure, creates nothing the second time.
create table gig_imports (
    user_id    uuid        not null references users (id) on delete cascade,
    id         uuid        not null,
    created_at timestamptz not null default now(),
    primary key (user_id, id)
);
alter table gigs add column import_id uuid;
create index gigs_import_idx on gigs (user_id, import_id) where import_id is not null;
