package com.example.backendgigsapp.service;

import com.example.backendgigsapp.dto.InsightsResponse;
import com.example.backendgigsapp.dto.PublicGig;
import com.example.backendgigsapp.dto.RecapResponse;
import com.example.backendgigsapp.dto.StoryResponse;
import com.example.backendgigsapp.exception.ApiException;
import com.example.backendgigsapp.repository.InsightsRepository;
import com.example.backendgigsapp.repository.InsightsRepository.Period;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** What the subscription opens. The access is checked by the controller: a cached answer skips this code. */
@Service
public class InsightsService {

    /** Before any gig: nobody here has seen one in the 19th century. */
    private static final LocalDate BEGINNING = LocalDate.of(1900, 1, 1);
    private static final int RANKING_SIZE = 5;

    private final InsightsRepository repository;

    public InsightsService(InsightsRepository repository) {
        this.repository = repository;
    }

    @Cacheable(cacheNames = "insights", key = StatsService.DAY_KEY)
    public InsightsResponse getInsights(UUID userId) {
        Period all = new Period(userId, BEGINNING, StatsService.today());
        return new InsightsResponse(
                repository.countPerMonth(all),
                repository.countPerWeekday(all),
                repository.findLongestMonthStreak(all),
                repository.findNewBandsPerYear(all),
                repository.findBestRatedBands(all, RANKING_SIZE),
                repository.findTopCities(all, RANKING_SIZE),
                repository.findSpendingPerYear(all),
                repository.findAveragePrice(all).orElse(null),
                repository.findMostExpensiveGig(all).orElse(null));
    }

    @Cacheable(cacheNames = "recaps", key = StatsService.DAY_KEY + " + ':' + #p1")
    public RecapResponse getRecap(UUID userId, int year) {
        Period period = periodOf(userId, year);
        LocalDate end = LocalDate.of(year, 12, 31);
        RecapResponse.Totals totals = repository.findTotals(period);
        if (totals.gigs() == 0) {
            throw noGig();
        }
        return new RecapResponse(year, end.isBefore(StatsService.today()), totals,
                repository.countGigs(new Period(userId, period.from().minusYears(1), end.minusYears(1))),
                repository.countNewBands(period),
                repository.countPerMonth(period),
                repository.findTopBands(period, RANKING_SIZE),
                repository.findTopVenue(period).orElse(null),
                repository.findFirstGig(period).orElse(null),
                repository.findLastGig(period).orElse(null),
                repository.findBestGig(period).orElse(null));
    }

    /** Oldest first. Not cached: it is asked for once, to draw the poster. */
    public List<PublicGig> getGigsOfYear(UUID userId, int year) {
        List<PublicGig> gigs = repository.findGigs(periodOf(userId, year));
        if (gigs.isEmpty()) {
            throw noGig();
        }
        return gigs;
    }

    /** Without a year, all the past gigs. */
    public StoryResponse getStory(UUID userId, Integer year) {
        Period period = year == null
                ? new Period(userId, BEGINNING, StatsService.today()) : periodOf(userId, year);
        RecapResponse.Totals totals = repository.findTotals(period);
        if (totals.gigs() == 0) {
            throw noGig();
        }
        return new StoryResponse(totals.gigs(), totals.bands(), totals.venues(), totals.cities(), totals.countries(),
                repository.countPerMonth(period), repository.findTopBands(period, RANKING_SIZE),
                repository.findTopVenue(period).orElse(null));
    }

    /** The past days of a year. A year that cannot have any is refused. */
    private static Period periodOf(UUID userId, int year) {
        LocalDate today = StatsService.today();
        if (year < BEGINNING.getYear() || year > today.getYear()) {
            throw noGig();
        }
        LocalDate end = LocalDate.of(year, 12, 31);
        return new Period(userId, LocalDate.of(year, 1, 1), end.isBefore(today) ? end : today);
    }

    private static ApiException noGig() {
        return new ApiException(HttpStatus.NOT_FOUND, "NO_GIG_THAT_YEAR", "There is no gig to show.");
    }
}
