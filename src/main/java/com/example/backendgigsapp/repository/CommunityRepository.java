package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.dto.Attendee;
import com.example.backendgigsapp.dto.BandStat;
import com.example.backendgigsapp.dto.CommunityStats;
import com.example.backendgigsapp.dto.ConcertSummary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What members share about artists, venues and concerts. It only reads "visible_gigs", which applies the privacy
 * choices of each user. A concert is a day at a venue: names are compared without case nor accents, and the most
 * used spelling is shown.
 */
@Repository
public class CommunityRepository {

    /** Which gigs a page is about. */
    public record Selection(String condition, Map<String, ?> params) {

        public static Selection artist(String name, LocalDate today) {
            return new Selection("""
                    g.gig_date <= :today and exists (
                        select from gig_artists ga join artists a on a.id = ga.artist_id
                        where ga.gig_id = g.id and a.search_name = search_key(:name))
                    """, Map.of("name", name, "today", today));
        }

        public static Selection venue(String name, String city, LocalDate today) {
            return new Selection("g.gig_date <= :today and g.venue_key = search_key(:name) and g.city_key = search_key(:city)",
                    Map.of("name", name, "city", city, "today", today));
        }

        public static Selection concert(LocalDate date, String venue, String city) {
            return new Selection("g.gig_date = :date and g.venue_key = search_key(:name) and g.city_key = search_key(:city)",
                    Map.of("date", date, "name", venue, "city", city));
        }
    }

    // The artists are looked for once the page is cut: only for the concerts that are shown.
    private static final String CONCERTS = """
            with concerts as (
                select g.gig_date, g.venue_key, g.city_key,
                       mode() within group (order by g.venue) as venue,
                       mode() within group (order by g.city) as city,
                       mode() within group (order by g.country) as country,
                       count(distinct g.user_id) as members, avg(g.rating) as average_rating
                from visible_gigs g
                where %s
                group by g.gig_date, g.venue_key, g.city_key
                order by g.gig_date desc, g.venue_key, g.city_key
                offset :offset limit :limit
            )
            select c.*, array(
                select mode() within group (order by a.name)
                from visible_gigs g join gig_artists ga on ga.gig_id = g.id join artists a on a.id = ga.artist_id
                where g.gig_date = c.gig_date and g.venue_key = c.venue_key and g.city_key = c.city_key
                group by a.search_name order by min(ga.position), a.search_name) as bands
            from concerts c
            order by c.gig_date desc, c.venue_key, c.city_key
            """;

    private final JdbcClient jdbcClient;

    public CommunityRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public CommunityStats findStats(Selection selection) {
        return jdbcClient.sql("""
                        select count(distinct g.user_id) as members,
                               count(distinct (g.gig_date, g.venue_key, g.city_key)) as concerts,
                               count(g.rating) as ratings, avg(g.rating) as average_rating
                        from visible_gigs g where %s
                        """.formatted(selection.condition()))
                .params(selection.params()).query(CommunityStats.class).single();
    }

    public List<ConcertSummary> findConcerts(Selection selection, long offset, int limit) {
        return jdbcClient.sql(CONCERTS.formatted(selection.condition()))
                .params(selection.params()).param("offset", offset).param("limit", limit)
                .query((row, index) -> new ConcertSummary(
                        row.getObject("gig_date", LocalDate.class),
                        row.getString("venue"), row.getString("city"), row.getString("country"),
                        List.of((String[]) row.getArray("bands").getArray()),
                        row.getLong("members"),
                        row.getObject("average_rating") == null ? null : row.getDouble("average_rating")))
                .list();
    }

    /** Artists seen at the most concerts, however many members were there. */
    public List<BandStat> findTopBands(Selection selection, int limit) {
        return jdbcClient.sql("""
                        select mode() within group (order by a.name) as band, count(distinct g.gig_date) as count
                        from visible_gigs g
                        join gig_artists ga on ga.gig_id = g.id
                        join artists a on a.id = ga.artist_id
                        where %s
                        group by a.search_name order by count desc, a.search_name limit :limit
                        """.formatted(selection.condition()))
                .params(selection.params()).param("limit", limit).query(BandStat.class).list();
    }

    /** The other members who were there, those the reader follows first. */
    public List<Attendee> findAttendees(Selection selection, UUID readerId, int limit) {
        return jdbcClient.sql("""
                        select login, followed, rating, review from (
                            select distinct on (g.user_id) g.login, g.rating, g.review,
                                   exists (select from follows f
                                           where f.follower_id = :readerId and f.followed_id = g.user_id) as followed
                            from visible_gigs g
                            where g.user_id <> :readerId and %s
                            order by g.user_id, g.rating desc nulls last, g.id
                        ) attendees
                        order by followed desc, lower(login) limit :limit
                        """.formatted(selection.condition()))
                .params(selection.params()).param("readerId", readerId).param("limit", limit)
                .query(Attendee.class).list();
    }

    /** Most used spelling of an artist, or null when no visible gig has it. */
    public String findArtistName(Selection selection) {
        return jdbcClient.sql("""
                        select mode() within group (order by a.name)
                        from visible_gigs g
                        join gig_artists ga on ga.gig_id = g.id
                        join artists a on a.id = ga.artist_id
                        where a.search_name = search_key(:name) and %s
                        """.formatted(selection.condition()))
                .params(selection.params()).query(String.class).optional().orElse(null);
    }
}
