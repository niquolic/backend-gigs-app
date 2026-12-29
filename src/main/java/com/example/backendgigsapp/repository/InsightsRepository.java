package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.dto.BandStat;
import com.example.backendgigsapp.dto.CityStat;
import com.example.backendgigsapp.dto.PricedGig;
import com.example.backendgigsapp.dto.PublicGig;
import com.example.backendgigsapp.dto.RatedBand;
import com.example.backendgigsapp.dto.RecapResponse;
import com.example.backendgigsapp.dto.VenueStat;
import com.example.backendgigsapp.dto.YearSpending;
import com.example.backendgigsapp.dto.YearStat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Statistics of the subscription. Every query is about the gigs of one user, between two days included. */
@Repository
public class InsightsRepository {

    /** Gigs that a query is about. */
    public record Period(UUID userId, LocalDate from, LocalDate to) {
    }

    private static final String IN_PERIOD = "g.user_id = :userId and g.gig_date between :from and :to";

    private static final String GIGS = """
            select g.gig_date, g.price, g.rating, g.review, v.name as venue, v.city, v.country,
                   array(select a.name from gig_artists ga join artists a on a.id = ga.artist_id
                         where ga.gig_id = g.id order by ga.position) as bands
            from gigs g join venues v on v.id = g.venue_id
            where\s""" + IN_PERIOD;

    private final JdbcClient jdbcClient;

    public InsightsRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** Twelve counts, from January. */
    public List<Long> countPerMonth(Period period) {
        return countPerPart("month", 12, period);
    }

    /** Seven counts, from Monday. */
    public List<Long> countPerWeekday(Period period) {
        return countPerPart("isodow", 7, period);
    }

    /** Longest run of consecutive months with at least one gig. */
    public int findLongestMonthStreak(Period period) {
        // In a run, the month and its position grow together: their difference stays the same.
        return query("""
                select coalesce(max(length), 0) from (
                    select count(*) as length from (
                        select month - row_number() over (order by month) as run from (
                            select distinct (extract(year from g.gig_date) * 12 + extract(month from g.gig_date))::int as month
                            from gigs g where %s) months) numbered
                    group by run) runs
                """.formatted(IN_PERIOD), period).query(Integer.class).single();
    }

    /** Artists seen for the first time, by year. The period must start with the first gig. */
    public List<YearStat> findNewBandsPerYear(Period period) {
        return query("""
                select extract(year from first_day)::int as year, count(*) as count from (
                    select min(g.gig_date) as first_day
                    from gigs g join gig_artists ga on ga.gig_id = g.id
                    where %s group by ga.artist_id) firsts
                group by year order by year
                """.formatted(IN_PERIOD), period).query(YearStat.class).list();
    }

    public List<RatedBand> findBestRatedBands(Period period, int limit) {
        return query("""
                select a.name as band, avg(g.rating) as average, count(distinct g.id) as count
                from gigs g join gig_artists ga on ga.gig_id = g.id join artists a on a.id = ga.artist_id
                where %s and g.rating is not null
                group by a.id, a.name order by average desc, count desc, a.name limit :limit
                """.formatted(IN_PERIOD), period).param("limit", limit).query(RatedBand.class).list();
    }

    public List<BandStat> findTopBands(Period period, int limit) {
        return query("""
                select a.name as band, count(*) as count
                from gigs g join gig_artists ga on ga.gig_id = g.id join artists a on a.id = ga.artist_id
                where %s group by a.id, a.name order by count desc, a.name limit :limit
                """.formatted(IN_PERIOD), period).param("limit", limit).query(BandStat.class).list();
    }

    public List<CityStat> findTopCities(Period period, int limit) {
        return query("""
                select v.city, v.country, count(*) as count
                from gigs g join venues v on v.id = g.venue_id
                where %s and v.city is not null
                group by v.city, v.country order by count desc, v.city, v.country limit :limit
                """.formatted(IN_PERIOD), period).param("limit", limit).query(CityStat.class).list();
    }

    public Optional<VenueStat> findTopVenue(Period period) {
        return query("""
                select v.name as venue, v.city, count(*) as count
                from gigs g join venues v on v.id = g.venue_id
                where %s and v.name is not null
                group by v.name, v.city order by count desc, v.name, v.city limit 1
                """.formatted(IN_PERIOD), period).query(VenueStat.class).optional();
    }

    public List<YearSpending> findSpendingPerYear(Period period) {
        return query("""
                select extract(year from g.gig_date)::int as year, coalesce(sum(g.price), 0) as total
                from gigs g where %s group by year order by year
                """.formatted(IN_PERIOD), period).query(YearSpending.class).list();
    }

    /** Without the free gigs. */
    public Optional<Double> findAveragePrice(Period period) {
        return query("select avg(g.price)::float8 from gigs g where %s and g.price > 0 having count(*) > 0"
                .formatted(IN_PERIOD), period).query(Double.class).optional();
    }

    public Optional<PricedGig> findMostExpensiveGig(Period period) {
        return query(GIGS + " and g.price > 0 order by g.price desc, g.gig_date desc, g.id limit 1", period)
                .query((row, index) -> new PricedGig(toGig(row), row.getDouble("price"))).optional();
    }

    public Optional<PublicGig> findFirstGig(Period period) {
        return findGig("order by g.gig_date, g.id", period);
    }

    public Optional<PublicGig> findLastGig(Period period) {
        return findGig("order by g.gig_date desc, g.id", period);
    }

    /** Every gig, oldest first. */
    public List<PublicGig> findGigs(Period period) {
        return query(GIGS + " order by g.gig_date, g.id", period).query((row, index) -> toGig(row)).list();
    }

    public Optional<PublicGig> findBestGig(Period period) {
        return findGig("and g.rating is not null order by g.rating desc, g.gig_date desc, g.id", period);
    }

    public RecapResponse.Totals findTotals(Period period) {
        return query("""
                select count(*) as gigs, count(distinct g.venue_id) as venues,
                       count(distinct (v.city, v.country)) filter (where v.city is not null) as cities,
                       count(distinct v.country) as countries,
                       coalesce(sum(g.price), 0) as spent, avg(g.rating) as average_rating,
                       (select count(distinct ga.artist_id) from gigs g join gig_artists ga on ga.gig_id = g.id
                        where %1$s) as bands
                from gigs g join venues v on v.id = g.venue_id where %1$s
                """.formatted(IN_PERIOD), period).query(RecapResponse.Totals.class).single();
    }

    public long countGigs(Period period) {
        return query("select count(*) from gigs g where " + IN_PERIOD, period).query(Long.class).single();
    }

    /** Artists of the period that the user had never seen before it. */
    public long countNewBands(Period period) {
        return query("""
                select count(distinct ga.artist_id) from gigs g join gig_artists ga on ga.gig_id = g.id
                where %s and not exists (
                    select from gigs older join gig_artists before on before.gig_id = older.id
                    where older.user_id = :userId and older.gig_date < :from and before.artist_id = ga.artist_id)
                """.formatted(IN_PERIOD), period).query(Long.class).single();
    }

    /** The part is one of the names above, never a value from a request. */
    private List<Long> countPerPart(String part, int parts, Period period) {
        return query("""
                select count(g.id) from generate_series(1, :parts) as part(number)
                left join gigs g on extract(%s from g.gig_date) = part.number and %s
                group by part.number order by part.number
                """.formatted(part, IN_PERIOD), period).param("parts", parts).query(Long.class).list();
    }

    private Optional<PublicGig> findGig(String choice, Period period) {
        return query(GIGS + " " + choice + " limit 1", period).query((row, index) -> toGig(row)).optional();
    }

    private JdbcClient.StatementSpec query(String sql, Period period) {
        return jdbcClient.sql(sql)
                .param("userId", period.userId()).param("from", period.from()).param("to", period.to());
    }

    private static PublicGig toGig(ResultSet row) throws SQLException {
        return new PublicGig(List.of((String[]) row.getArray("bands").getArray()),
                row.getObject("gig_date", LocalDate.class),
                row.getString("venue"), row.getString("city"), row.getString("country"),
                row.getObject("rating") == null ? null : row.getDouble("rating"), row.getString("review"));
    }
}
