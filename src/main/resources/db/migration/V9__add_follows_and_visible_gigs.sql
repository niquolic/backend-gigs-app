-- Who follows whom. A row stays when the followed profile becomes private: every read checks the profile,
-- so that nothing shows until it is public again.
create table follows (
    follower_id uuid        not null references users (id) on delete cascade,
    followed_id uuid        not null references users (id) on delete cascade,
    created_at  timestamptz not null default now(),
    primary key (follower_id, followed_id),
    check (follower_id <> followed_id)
);
create index follows_followed_idx on follows (followed_id);

-- The gigs that other users can see, and nothing else about them: no price, a review only if its owner shows
-- reviews, an upcoming gig only if they show those. Every query that mixes users reads this view, so that the
-- privacy choices are written once. The day changes in Paris, as in StatsService.
create view visible_gigs as
select g.id, g.user_id, u.login, g.gig_date, g.rating,
       case when u.profile_show_reviews then g.review end as review,
       v.name as venue, v.city, v.country, v.search_name as venue_key, v.search_city as city_key
from gigs g
join users u on u.id = g.user_id
join venues v on v.id = g.venue_id
where u.profile_public
  and (u.profile_show_upcoming or g.gig_date <= (now() at time zone 'Europe/Paris')::date);

create index artists_search_name_idx on artists (search_name);
create index venues_search_name_idx on venues (search_name, search_city);
