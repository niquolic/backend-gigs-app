package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.dto.Place;
import com.example.backendgigsapp.dto.PlaceName;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** Cities of the world, and what the members said about theirs. The names are compared with place_key (V15). */
@Repository
public class PlaceRepository {

    /** Written name of a city, without what does not matter. The parts are empty when the name is missing. */
    public record Key(String city, String country) {
    }

    /** Gigs of one day in one city. */
    public record Visit(Key key, PlaceName name, LocalDate date, long gigs) {
    }

    /** weight ranks the cities of a name: by population, and ten times more under their main name. */
    public record Candidate(Place place, long weight) {
    }

    private static final String PLACE = "c.id, c.name, c.region, c.country_code, c.latitude, c.longitude";

    private final JdbcClient jdbcClient;

    public PlaceRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<Visit> findVisits(UUID userId, LocalDate today) {
        return jdbcClient.sql("""
                        select coalesce(place_key(v.city), '') as city_key, coalesce(place_key(v.country), '') as country_key,
                               v.city, v.country, g.gig_date, count(*) as gigs
                        from gigs g join venues v on v.id = g.venue_id
                        where g.user_id = :userId and g.gig_date <= :today
                        group by v.city, v.country, g.gig_date
                        order by g.gig_date, v.city, v.country
                        """)
                .param("userId", userId).param("today", today)
                .query((row, index) -> new Visit(toKey(row), new PlaceName(row.getString("city"), row.getString("country")),
                        row.getObject("gig_date", LocalDate.class), row.getLong("gigs")))
                .list();
    }

    /** Codes of the countries that are known, by key. */
    public Map<String, String> findCountryCodes(Collection<Key> keys) {
        Map<String, String> codes = new HashMap<>();
        jdbcClient.sql("select name_key, country_code from country_names where name_key = any(:names)")
                .param("names", keys.stream().map(Key::country).distinct().toArray(String[]::new))
                .query(row -> {
                    codes.put(row.getString("name_key"), row.getString("country_code"));
                });
        return codes;
    }

    /** Cities that have the name, in the country, the most likely first. */
    public Map<Key, List<Candidate>> findCandidates(Collection<Key> keys) {
        return jdbcClient.sql("""
                        select asked.city_key, asked.country_key, %s,
                               greatest(c.population, 1)::bigint * case when c.name_key = asked.city_key then 10 else 1 end as weight
                        from unnest(:cities, :countries) as asked(city_key, country_key)
                        join country_names n on n.name_key = asked.country_key
                        cross join lateral (
                            select id from cities where name_key = asked.city_key
                            union select city_id from city_names where name_key = asked.city_key) named
                        join cities c on c.id = named.id and c.country_code = n.country_code
                        order by weight desc, c.id
                        """.formatted(PLACE))
                .param("cities", keys.stream().map(Key::city).toArray(String[]::new))
                .param("countries", keys.stream().map(Key::country).toArray(String[]::new))
                .query((row, index) -> Map.entry(toKey(row), new Candidate(toPlace(row), row.getLong("weight"))))
                .list().stream()
                .collect(Collectors.groupingBy(Map.Entry::getKey,
                        Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
    }

    /** What the member said about the cities they wrote. */
    public Map<Key, Place> findChoices(UUID userId) {
        Map<Key, Place> choices = new HashMap<>();
        jdbcClient.sql("""
                        select p.city_key, p.country_key, %s from user_places p join cities c on c.id = p.city_id
                        where p.user_id = :userId
                        """.formatted(PLACE))
                .param("userId", userId)
                .query(row -> {
                    choices.put(toKey(row), toPlace(row));
                });
        return choices;
    }

    /** Only keeps the names that the member has in their gigs. */
    public void saveChoice(UUID userId, List<PlaceName> names, int cityId) {
        jdbcClient.sql("""
                        insert into user_places (user_id, city_key, country_key, city_id)
                        select distinct g.user_id, place_key(v.city), place_key(v.country), :cityId
                        from unnest(:cities, :countries) as asked(city, country)
                        join venues v on place_key(v.city) = place_key(asked.city) and place_key(v.country) = place_key(asked.country)
                        join gigs g on g.venue_id = v.id
                        where g.user_id = :userId
                        on conflict (user_id, city_key, country_key) do update set city_id = excluded.city_id
                        """)
                .param("userId", userId).param("cityId", cityId)
                .param("cities", names.stream().map(PlaceName::city).toArray(String[]::new))
                .param("countries", names.stream().map(PlaceName::country).toArray(String[]::new))
                .update();
    }

    public Optional<Place> findHome(UUID userId) {
        return jdbcClient.sql("select %s from user_homes h join cities c on c.id = h.city_id where h.user_id = :userId"
                        .formatted(PLACE))
                .param("userId", userId).query((row, index) -> toPlace(row)).optional();
    }

    public void saveHome(UUID userId, int cityId) {
        jdbcClient.sql("""
                        insert into user_homes (user_id, city_id) values (:userId, :cityId)
                        on conflict (user_id) do update set city_id = excluded.city_id
                        """)
                .param("userId", userId).param("cityId", cityId).update();
    }

    public void deleteHome(UUID userId) {
        jdbcClient.sql("delete from user_homes where user_id = :userId").param("userId", userId).update();
    }

    public boolean exists(int cityId) {
        return jdbcClient.sql("select exists (select from cities where id = :id)")
                .param("id", cityId).query(Boolean.class).single();
    }

    /** Cities with a name that starts with the text: first the ones that have exactly this name, then the largest. */
    public List<Place> search(String text, int limit) {
        return jdbcClient.sql("""
                        with query as (select place_key(:text) as key)
                        select %s from (
                            select id, name_key = key as exact from cities, query
                            where key <> '' and name_key >= key and name_key < key || chr(1114111)
                            union all
                            select city_id, name_key = key from city_names, query
                            where key <> '' and name_key >= key and name_key < key || chr(1114111)) found
                        join cities c on c.id = found.id
                        group by c.id order by bool_or(exact) desc, c.population desc, c.id limit :limit
                        """.formatted(PLACE))
                .param("text", text).param("limit", limit)
                .query((row, index) -> toPlace(row)).list();
    }

    private static Key toKey(ResultSet row) throws SQLException {
        return new Key(row.getString("city_key"), row.getString("country_key"));
    }

    private static Place toPlace(ResultSet row) throws SQLException {
        return new Place(row.getInt("id"), row.getString("name"), row.getString("region"), row.getString("country_code"),
                row.getDouble("latitude"), row.getDouble("longitude"));
    }
}
