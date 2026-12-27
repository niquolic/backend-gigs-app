package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.dto.FeedGig;
import com.example.backendgigsapp.dto.Member;
import com.example.backendgigsapp.dto.PublicGig;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Everything here is read by other users: only those whose profile is public are named or shown. */
@Repository
public class FollowRepository {

    private static final String MEMBERS = """
            select u.login,
                   (select count(*) from gigs g where g.user_id = u.id and g.gig_date <= :today) as total_gigs,
                   exists (select from follows mine
                           where mine.follower_id = :userId and mine.followed_id = u.id) as followed
            from users u %s
            """;

    private static final String FEED = """
            select g.login, g.gig_date, g.venue, g.city, g.country, g.rating, g.review,
                   array(select a.name from gig_artists ga join artists a on a.id = ga.artist_id
                         where ga.gig_id = g.id order by ga.position) as bands
            from follows f join visible_gigs g on g.user_id = f.followed_id
            where f.follower_id = :userId and %s
            offset :offset limit :limit
            """;

    private final JdbcClient jdbcClient;

    public FollowRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public void follow(UUID userId, UUID followedId) {
        jdbcClient.sql("insert into follows (follower_id, followed_id) values (:userId, :followedId) on conflict do nothing")
                .param("userId", userId).param("followedId", followedId).update();
    }

    public void unfollow(UUID userId, UUID followedId) {
        jdbcClient.sql("delete from follows where follower_id = :userId and followed_id = :followedId")
                .param("userId", userId).param("followedId", followedId).update();
    }

    public boolean isFollowing(UUID userId, UUID followedId) {
        return jdbcClient.sql("select exists (select from follows where follower_id = :userId and followed_id = :followedId)")
                .param("userId", userId).param("followedId", followedId).query(Boolean.class).single();
    }

    public long countFollowers(UUID userId) {
        return jdbcClient.sql("select count(*) from follows where followed_id = :userId")
                .param("userId", userId).query(Long.class).single();
    }

    /** Logins that start with the text come first. */
    public List<Member> search(UUID userId, String text, LocalDate today, int limit) {
        return members("""
                where u.profile_public and u.id <> :userId and position(lower(:text) in lower(u.login)) > 0
                order by starts_with(lower(u.login), lower(:text)) desc, lower(u.login)
                limit :limit
                """, userId, today, limit)
                .param("text", text).query(Member.class).list();
    }

    public List<Member> findFollowing(UUID userId, LocalDate today, int limit) {
        return members("""
                join follows f on f.followed_id = u.id and f.follower_id = :userId
                where u.profile_public order by lower(u.login) limit :limit
                """, userId, today, limit).query(Member.class).list();
    }

    /** Latest first. */
    public List<Member> findFollowers(UUID userId, LocalDate today, int limit) {
        return members("""
                join follows f on f.follower_id = u.id and f.followed_id = :userId
                where u.profile_public order by f.created_at desc, u.id limit :limit
                """, userId, today, limit).query(Member.class).list();
    }

    /** Latest gigs first, by the day of the gig: an old collection that is imported does not flood the feed. */
    public List<FeedGig> findPastGigs(UUID userId, LocalDate today, long offset, int limit) {
        return feed("g.gig_date <= :today order by g.gig_date desc, g.id", userId, today, offset, limit);
    }

    /** Soonest first, only from the users who chose to show them. */
    public List<FeedGig> findUpcomingGigs(UUID userId, LocalDate today, int limit) {
        return feed("g.gig_date > :today order by g.gig_date, g.id", userId, today, 0, limit);
    }

    private JdbcClient.StatementSpec members(String selection, UUID userId, LocalDate today, int limit) {
        return jdbcClient.sql(MEMBERS.formatted(selection))
                .param("userId", userId).param("today", today).param("limit", limit);
    }

    private List<FeedGig> feed(String selection, UUID userId, LocalDate today, long offset, int limit) {
        return jdbcClient.sql(FEED.formatted(selection))
                .param("userId", userId).param("today", today).param("offset", offset).param("limit", limit)
                .query((row, index) -> new FeedGig(row.getString("login"), new PublicGig(
                        List.of((String[]) row.getArray("bands").getArray()),
                        row.getObject("gig_date", LocalDate.class),
                        row.getString("venue"), row.getString("city"), row.getString("country"),
                        row.getObject("rating") == null ? null : row.getDouble("rating"),
                        row.getString("review"))))
                .list();
    }
}
