package com.example.backendgigsapp.service;

import com.example.backendgigsapp.dto.InsightsResponse;
import com.example.backendgigsapp.dto.RecapResponse;
import com.example.backendgigsapp.exception.ApiException;
import com.example.backendgigsapp.repository.InsightsRepository;
import com.example.backendgigsapp.repository.InsightsRepository.Period;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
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
        LocalDate today = StatsService.today();
        if (year < BEGINNING.getYear() || year > today.getYear()) {
            throw noGig();
        }
        LocalDate start = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year, 12, 31);
        Period period = new Period(userId, start, end.isBefore(today) ? end : today);
        RecapResponse.Totals totals = repository.findTotals(period);
        if (totals.gigs() == 0) {
            throw noGig();
        }
        return new RecapResponse(year, end.isBefore(today), totals,
                repository.countGigs(new Period(userId, start.minusYears(1), end.minusYears(1))),
                repository.countNewBands(period),
                repository.countPerMonth(period),
                repository.findTopBands(period, RANKING_SIZE),
                repository.findTopVenue(period).orElse(null),
                repository.findFirstGig(period).orElse(null),
                repository.findLastGig(period).orElse(null),
                repository.findBestGig(period).orElse(null));
    }

    private static ApiException noGig() {
        return new ApiException(HttpStatus.NOT_FOUND, "NO_GIG_THAT_YEAR", "There is no gig in this year.");
    }
}
