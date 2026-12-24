package com.example.backendgigsapp.service;

import com.example.backendgigsapp.dto.BandStat;
import com.example.backendgigsapp.dto.BandStatsPageResponse;
import com.example.backendgigsapp.dto.CountryStat;
import com.example.backendgigsapp.dto.CountryStatsPageResponse;
import com.example.backendgigsapp.dto.GigStatsResponse;
import com.example.backendgigsapp.dto.RatingStat;
import com.example.backendgigsapp.dto.RatingStatsResponse;
import com.example.backendgigsapp.dto.VenueStat;
import com.example.backendgigsapp.dto.VenueStatsPageResponse;
import com.example.backendgigsapp.dto.YearStat;
import com.example.backendgigsapp.dto.YearStatsPageResponse;
import com.example.backendgigsapp.repository.StatsRepository;
import org.springframework.stereotype.Service;
import org.springframework.cache.annotation.Cacheable;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Service
public class StatsService {

    // Decides when a gig is over and when "this year" starts; the server itself runs in UTC.
    private static final ZoneId ZONE = ZoneId.of("Europe/Paris");

    // The day is part of the key: an upcoming gig enters the statistics when its day comes.
    private static final String DAY_KEY =
            "#p0 + ':' + T(com.example.backendgigsapp.service.StatsService).today()";

    private static final int BAND_PAGE_SIZE = 5;
    private static final int COUNTRY_PAGE_SIZE = 5;
    private static final int VENUE_PAGE_SIZE = 5;
    private static final int YEAR_PAGE_SIZE = 5;

    private final StatsRepository statsRepository;

    public StatsService(StatsRepository statsRepository) {
        this.statsRepository = statsRepository;
    }

    @Cacheable(cacheNames = "bandStats", key = DAY_KEY + " + ':' + #p1")
    public BandStatsPageResponse getStatsOfUser(UUID userId, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative.");
        }

        long offset = (long) page * BAND_PAGE_SIZE;
        List<BandStat> results = statsRepository.findBandsByUserId(
                userId,
                today(),
                offset,
                BAND_PAGE_SIZE + 1
        );

        boolean hasNext = results.size() > BAND_PAGE_SIZE;
        List<BandStat> bands = hasNext
                ? List.copyOf(results.subList(0, BAND_PAGE_SIZE))
                : List.copyOf(results);

        return new BandStatsPageResponse(bands, page, BAND_PAGE_SIZE, hasNext);
    }

    @Cacheable(cacheNames = "gigStats", key = DAY_KEY)
    public GigStatsResponse getGigStats(UUID userId) {
        LocalDate today = today();
        return statsRepository.findGigStats(userId, today.withDayOfYear(1), today);
    }

    @Cacheable(cacheNames = "countryStats", key = DAY_KEY)
    public List<CountryStat> getCountryStatsOfUser(UUID userId) {
        return statsRepository.findCountriesByUserId(userId, today(), 0, COUNTRY_PAGE_SIZE);
    }

    @Cacheable(cacheNames = "countryRanking", key = DAY_KEY + " + ':' + #p1")
    public CountryStatsPageResponse getCountryRankingOfUser(UUID userId, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative.");
        }

        long offset = (long) page * COUNTRY_PAGE_SIZE;
        List<CountryStat> results = statsRepository.findCountriesByUserId(
                userId,
                today(),
                offset,
                COUNTRY_PAGE_SIZE + 1
        );

        boolean hasNext = results.size() > COUNTRY_PAGE_SIZE;
        List<CountryStat> countries = hasNext
                ? List.copyOf(results.subList(0, COUNTRY_PAGE_SIZE))
                : List.copyOf(results);

        return new CountryStatsPageResponse(countries, page, COUNTRY_PAGE_SIZE, hasNext);
    }

    @Cacheable(cacheNames = "venueStats", key = DAY_KEY + " + ':' + #p1")
    public VenueStatsPageResponse getVenueStatsOfUser(UUID userId, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative.");
        }

        long offset = (long) page * VENUE_PAGE_SIZE;
        List<VenueStat> results = statsRepository.findVenuesByUserId(
                userId,
                today(),
                offset,
                VENUE_PAGE_SIZE + 1
        );

        boolean hasNext = results.size() > VENUE_PAGE_SIZE;
        List<VenueStat> venues = hasNext
                ? List.copyOf(results.subList(0, VENUE_PAGE_SIZE))
                : List.copyOf(results);

        return new VenueStatsPageResponse(venues, page, VENUE_PAGE_SIZE, hasNext);
    }

    @Cacheable(cacheNames = "yearStats", key = DAY_KEY + " + ':' + #p1")
    public YearStatsPageResponse getYearStatsOfUser(UUID userId, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative.");
        }

        long offset = (long) page * YEAR_PAGE_SIZE;
        List<YearStat> results = statsRepository.findYearsByUserId(
                userId,
                today(),
                offset,
                YEAR_PAGE_SIZE + 1
        );

        boolean hasNext = results.size() > YEAR_PAGE_SIZE;
        List<YearStat> years = hasNext
                ? List.copyOf(results.subList(0, YEAR_PAGE_SIZE))
                : List.copyOf(results);

        return new YearStatsPageResponse(years, page, YEAR_PAGE_SIZE, hasNext);
    }

    @Cacheable(cacheNames = "gigsPerYear", key = DAY_KEY)
    public List<YearStat> getGigsPerYearOfUser(UUID userId) {
        return statsRepository.findGigsPerYear(userId, today());
    }

    @Cacheable(cacheNames = "ratingStats", key = DAY_KEY)
    public RatingStatsResponse getRatingStatsOfUser(UUID userId) {
        List<RatingStat> distribution = statsRepository.findRatings(userId, today());
        long count = distribution.stream().mapToLong(RatingStat::count).sum();
        Double average = count == 0 ? null
                : distribution.stream().mapToDouble(stat -> stat.rating() * stat.count()).sum() / count;
        return new RatingStatsResponse(average, count, distribution);
    }

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }
}
