-- Cities of the world, for the map of the subscribers: see docs/places.md. V16 fills these three tables.

-- Text compared to recognise a place: "Villeneuve d'Ascq" is "Villeneuve-d'Ascq", and "St Malo" is "Saint-Malo".
create function place_key(name text) returns text
    language sql immutable strict parallel safe
    return regexp_replace(trim(regexp_replace(search_key(name), '[^[:alnum:]]+', ' ', 'g')), '\mst(e?)\M', 'saint\1', 'g');

-- The keys are sorted by letter code, so that an index also finds the names that start with a text.
create table cities (
    -- Identifier in GeoNames: it stays the same in a newer list.
    id           int primary key,
    name         text             not null,
    -- Region, or department in France, to tell two cities of the same name apart. It can be empty.
    region       text             not null,
    country_code text             not null check (country_code ~ '^[A-Z]{2}$'),
    latitude     double precision not null,
    longitude    double precision not null,
    population   int              not null,
    name_key     text collate "C" not null generated always as (place_key(name)) stored
);
create index cities_name_key_idx on cities (name_key);

-- Other names of a city, such as "Londres" for London.
create table city_names (
    city_id  int              not null references cities (id) on delete cascade,
    name_key text collate "C" not null,
    primary key (name_key, city_id)
);

-- Names of the countries in several languages. A name can only mean one of them.
create table country_names (
    name_key     text collate "C" primary key,
    country_code text not null
);

-- City where the kilometres of a member start. Never shown to the others.
create table user_homes (
    user_id uuid primary key references users (id) on delete cascade,
    city_id int not null references cities (id)
);

-- Where a city written by a member is, when they said it themselves.
create table user_places (
    user_id     uuid not null references users (id) on delete cascade,
    city_key    text not null,
    country_key text not null,
    city_id     int  not null references cities (id),
    primary key (user_id, city_key, country_key)
);
