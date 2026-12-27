-- A profile is private until its owner says otherwise. Reviews and upcoming gigs have their own choice:
-- a review can be personal, and an upcoming gig tells strangers where someone will be.
alter table users
    add column profile_public        boolean not null default false,
    add column profile_show_reviews  boolean not null default false,
    add column profile_show_upcoming boolean not null default false;
