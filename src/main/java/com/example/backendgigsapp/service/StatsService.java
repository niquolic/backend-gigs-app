package com.example.backendgigsapp.service;

import com.example.backendgigsapp.dto.BandStat;
import com.example.backendgigsapp.dto.BandStatsPageResponse;
import com.example.backendgigsapp.dto.CountryStat;
import com.example.backendgigsapp.dto.GigStatsResponse;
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

    // Decides when "this year" starts; the server itself runs in UTC.
    public static final ZoneId YEAR_ZONE = ZoneId.of("Europe/Paris");

    private static final int BAND_PAGE_SIZE = 5;
    private static final int VENUE_PAGE_SIZE = 5;
    private static final int YEAR_PAGE_SIZE = 5;

    private final StatsRepository statsRepository;

    public StatsService(StatsRepository statsRepository) {
        this.statsRepository = statsRepository;
    }

    @Cacheable(cacheNames = "bandStats", key = "#p0 + ':' + #p1")
    public BandStatsPageResponse getStatsOfUser(UUID userId, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative.");
        }

        long offset = (long) page * BAND_PAGE_SIZE;
        List<BandStat> results = statsRepository.findBandsByUserId(
                userId,
                offset,
                BAND_PAGE_SIZE + 1
        );

        boolean hasNext = results.size() > BAND_PAGE_SIZE;
        List<BandStat> bands = hasNext
                ? List.copyOf(results.subList(0, BAND_PAGE_SIZE))
                : List.copyOf(results);

        return new BandStatsPageResponse(bands, page, BAND_PAGE_SIZE, hasNext);
    }

    // The year is part of the key because these stats include current-year totals.
    @Cacheable(cacheNames = "gigStats", key = "#p0 + ':' + T(java.time.Year).now(T(com.example.backendgigsapp.service.StatsService).YEAR_ZONE)")
    public GigStatsResponse getGigStats(UUID userId) {
        LocalDate yearStart = LocalDate.now(YEAR_ZONE).withDayOfYear(1);
        return statsRepository.findGigStats(userId, yearStart, yearStart.plusYears(1));
    }

    @Cacheable(cacheNames = "countryStats", key = "#p0")
    public List<CountryStat> getCountryStatsOfUser(UUID userId) {
        return statsRepository.findTop5CountryByUserId(userId);
    }

    @Cacheable(cacheNames = "venueStats", key = "#p0 + ':' + #p1")
    public VenueStatsPageResponse getVenueStatsOfUser(UUID userId, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative.");
        }

        long offset = (long) page * VENUE_PAGE_SIZE;
        List<VenueStat> results = statsRepository.findVenuesByUserId(
                userId,
                offset,
                VENUE_PAGE_SIZE + 1
        );

        boolean hasNext = results.size() > VENUE_PAGE_SIZE;
        List<VenueStat> venues = hasNext
                ? List.copyOf(results.subList(0, VENUE_PAGE_SIZE))
                : List.copyOf(results);

        return new VenueStatsPageResponse(venues, page, VENUE_PAGE_SIZE, hasNext);
    }

    @Cacheable(cacheNames = "yearStats", key = "#p0 + ':' + #p1")
    public YearStatsPageResponse getYearStatsOfUser(UUID userId, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative.");
        }

        long offset = (long) page * YEAR_PAGE_SIZE;
        List<YearStat> results = statsRepository.findYearsByUserId(
                userId,
                offset,
                YEAR_PAGE_SIZE + 1
        );

        boolean hasNext = results.size() > YEAR_PAGE_SIZE;
        List<YearStat> years = hasNext
                ? List.copyOf(results.subList(0, YEAR_PAGE_SIZE))
                : List.copyOf(results);

        return new YearStatsPageResponse(years, page, YEAR_PAGE_SIZE, hasNext);
    }
}
