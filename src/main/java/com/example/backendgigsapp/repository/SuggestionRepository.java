package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.dto.VenueSuggestion;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Names already entered by any user. Only names used by a current gig are suggested, so a typo that was
 * corrected disappears. Spellings that differ by case or accents count as one: the most used is suggested.
 */
@Repository
public class SuggestionRepository {

    // Names with a word that starts with the text come first: "mu" means "Muse" more than "Samuel".
    // Then the most used come first, which leaves typos and private places at the end.
    private static final String SEARCH = """
            with query as (select search_key(:text) as text),
            used as (%s),
            spelled as (
                select distinct on (key) *, sum(users) over (partition by key) as popularity
                from used order by key, users desc, name
            )
            select spelled.* from spelled, query
            order by position(' ' || query.text in ' ' || match) > 0 desc, popularity desc, name
            limit :limit
            """;

    private static final String ARTISTS = SEARCH.formatted("""
            select name, search_name as key, search_name as match, user_count as users
            from artists, query
            where user_count > 0 and position(query.text in search_name) > 0
            """);

    private static final String VENUES = SEARCH.formatted("""
            select name, city, country, search_name as match, user_count as users,
                   (search_name, search_city, search_country) as key
            from venues, query
            where user_count > 0 and city is not null and country is not null
              and position(query.text in search_name) > 0
            """);

    private static final String CITIES = SEARCH.formatted("""
            select city as name, search_city as key, search_city as match, sum(user_count) as users
            from venues, query
            where user_count > 0 and position(query.text in search_city) > 0
            group by city, search_city
            """);

    private static final String COUNTRIES = SEARCH.formatted("""
            select country as name, search_country as key, search_country as match, sum(user_count) as users
            from venues, query
            where user_count > 0 and position(query.text in search_country) > 0
            group by country, search_country
            """);

    // A place is only known when most of its users agree: the same name can exist in several cities.
    private static final String KNOWN_VENUES = """
            with used as (
                select search_name, city, country, sum(user_count) as users,
                       sum(sum(user_count)) over (partition by search_name) as total
                from venues
                where user_count > 0 and city is not null and country is not null
                  and search_name in (select search_key(name) from unnest(:names) name)
                group by search_name, city, country
            )
            select asked.name, used.city, used.country
            from unnest(:names) as asked(name) join used on used.search_name = search_key(asked.name)
            where used.users * 2 > used.total
            """;

    private static final String KNOWN_CITIES = """
            with used as (
                select search_city, country, sum(user_count) as users,
                       sum(sum(user_count)) over (partition by search_city) as total
                from venues
                where user_count > 0 and country is not null
                  and search_city in (select search_key(name) from unnest(:names) name)
                group by search_city, country
            )
            select asked.name, used.country
            from unnest(:names) as asked(name) join used on used.search_city = search_key(asked.name)
            where used.users * 2 > used.total
            """;

    private final JdbcClient jdbcClient;

    public SuggestionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<String> findArtists(String text, int limit) {
        return names(ARTISTS, text, limit);
    }

    public List<String> findCities(String text, int limit) {
        return names(CITIES, text, limit);
    }

    public List<String> findCountries(String text, int limit) {
        return names(COUNTRIES, text, limit);
    }

    public List<VenueSuggestion> findVenues(String text, int limit) {
        return search(VENUES, text, limit)
                .query((row, index) -> new VenueSuggestion(
                        row.getString("name"), row.getString("city"), row.getString("country")))
                .list();
    }

    /** City and country of the venues that are known, with the names as they were asked. */
    public List<VenueSuggestion> findKnownVenues(List<String> names) {
        return jdbcClient.sql(KNOWN_VENUES).param("names", names.toArray(String[]::new))
                .query((row, index) -> new VenueSuggestion(
                        row.getString("name"), row.getString("city"), row.getString("country")))
                .list();
    }

    /** Country of the cities that are known, with the names as they were asked. */
    public Map<String, String> findKnownCities(List<String> names) {
        return jdbcClient.sql(KNOWN_CITIES).param("names", names.toArray(String[]::new))
                .query(rows -> {
                    Map<String, String> countries = new HashMap<>();
                    while (rows.next()) {
                        countries.put(rows.getString("name"), rows.getString("country"));
                    }
                    return countries;
                });
    }

    private List<String> names(String sql, String text, int limit) {
        return search(sql, text, limit).query((row, index) -> row.getString("name")).list();
    }

    private JdbcClient.StatementSpec search(String sql, String text, int limit) {
        return jdbcClient.sql(sql).param("text", text).param("limit", limit);
    }
}
