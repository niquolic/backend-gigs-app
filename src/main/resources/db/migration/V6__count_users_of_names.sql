-- Text compared by the suggestions: without case nor accents. "immutable" allows a stored column; it holds
-- because the accent rules are never changed.
create function search_key(name text) returns text
    language sql immutable strict parallel safe
    return lower(public.unaccent('public.unaccent'::regdictionary, name));

-- Number of different users of a name. Counting them while someone types would be too slow, so the count
-- is stored. See PopularityRepository.
alter table artists
    add column search_name text generated always as (search_key(name)) stored,
    add column user_count  int not null default 0;
alter table venues
    add column search_name    text generated always as (search_key(name)) stored,
    add column search_city    text generated always as (search_key(city)) stored,
    add column search_country text generated always as (search_key(country)) stored,
    add column user_count     int not null default 0;

update artists a set user_count = used.users
from (select ga.artist_id, count(distinct g.user_id) as users
      from gig_artists ga join gigs g on g.id = ga.gig_id group by ga.artist_id) used
where used.artist_id = a.id;

update venues v set user_count = used.users
from (select venue_id, count(distinct user_id) as users from gigs group by venue_id) used
where used.venue_id = v.id;
