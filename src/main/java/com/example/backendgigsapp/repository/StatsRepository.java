package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.dto.BandStat;
import com.example.backendgigsapp.dto.CountryStat;
import com.example.backendgigsapp.dto.GigStatsResponse;
import com.example.backendgigsapp.dto.RatingStat;
import com.example.backendgigsapp.dto.VenueStat;
import com.example.backendgigsapp.dto.YearStat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Upcoming gigs are never counted: every query stops at the given day. */
@Repository
public class StatsRepository {

    private final JdbcClient jdbcClient;

    public StatsRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public GigStatsResponse findGigStats(UUID userId, LocalDate yearStart, LocalDate today) {
        // Each band counts once, however many times the user has seen it.
        return jdbcClient.sql("""
                        select count(*) as total_number_of_gigs,
                               count(*) filter (where gig_date >= :start) as total_number_of_gigs_this_year,
                               coalesce(sum(price), 0) as total_price,
                               coalesce(sum(price) filter (where gig_date >= :start), 0) as price_this_year,
                               (select count(distinct ga.artist_id)
                                from gig_artists ga join gigs g on g.id = ga.gig_id
                                where g.user_id = :userId and g.gig_date <= :today) as total_number_of_bands
                        from gigs
                        where user_id = :userId and gig_date <= :today
                        """)
                .param("userId", userId)
                .param("start", yearStart)
                .param("today", today)
                .query(GigStatsResponse.class)
                .single();
    }

    public List<BandStat> findBandsByUserId(UUID userId, LocalDate today, long offset, int limit) {
        return jdbcClient.sql("""
                        select a.name as band, count(*) as count
                        from gigs g
                        join gig_artists ga on ga.gig_id = g.id
                        join artists a on a.id = ga.artist_id
                        where g.user_id = :userId and g.gig_date <= :today
                        group by a.id, a.name
                        order by count desc, a.name
                        offset :offset limit :limit
                        """)
                .param("userId", userId)
                .param("today", today)
                .param("offset", offset)
                .param("limit", limit)
                .query(BandStat.class)
                .list();
    }

    public List<CountryStat> findCountriesByUserId(UUID userId, LocalDate today, long offset, int limit) {
        return jdbcClient.sql("""
                        select v.country, count(*) as count
                        from gigs g join venues v on v.id = g.venue_id
                        where g.user_id = :userId and g.gig_date <= :today and v.country is not null
                        group by v.country
                        order by count desc, v.country
                        offset :offset limit :limit
                        """)
                .param("userId", userId)
                .param("today", today)
                .param("offset", offset)
                .param("limit", limit)
                .query(CountryStat.class)
                .list();
    }

    // Venues are grouped with their city: the same name can exist in several cities.
    public List<VenueStat> findVenuesByUserId(UUID userId, LocalDate today, long offset, int limit) {
        return jdbcClient.sql("""
                        select v.name as venue, v.city, count(*) as count
                        from gigs g join venues v on v.id = g.venue_id
                        where g.user_id = :userId and g.gig_date <= :today and v.name is not null
                        group by v.name, v.city
                        order by count desc, v.name, v.city
                        offset :offset limit :limit
                        """)
                .param("userId", userId)
                .param("today", today)
                .param("offset", offset)
                .param("limit", limit)
                .query(VenueStat.class)
                .list();
    }

    public List<YearStat> findYearsByUserId(UUID userId, LocalDate today, long offset, int limit) {
        return jdbcClient.sql("""
                        select extract(year from gig_date)::int as year, count(*) as count
                        from gigs
                        where user_id = :userId and gig_date <= :today
                        group by year
                        order by count desc, year desc
                        offset :offset limit :limit
                        """)
                .param("userId", userId)
                .param("today", today)
                .param("offset", offset)
                .param("limit", limit)
                .query(YearStat.class)
                .list();
    }

    public List<YearStat> findGigsPerYear(UUID userId, LocalDate today) {
        return jdbcClient.sql("""
                        select extract(year from gig_date)::int as year, count(*) as count
                        from gigs
                        where user_id = :userId and gig_date <= :today
                        group by year
                        order by year
                        """)
                .param("userId", userId)
                .param("today", today)
                .query(YearStat.class)
                .list();
    }

    public List<RatingStat> findRatings(UUID userId, LocalDate today) {
        return jdbcClient.sql("""
                        select rating, count(*) as count
                        from gigs
                        where user_id = :userId and gig_date <= :today and rating is not null
                        group by rating
                        order by rating
                        """)
                .param("userId", userId)
                .param("today", today)
                .query(RatingStat.class)
                .list();
    }
}
