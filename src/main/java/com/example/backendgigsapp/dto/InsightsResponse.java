package com.example.backendgigsapp.dto;

import java.util.List;

/**
 * Advanced statistics. months goes from January to December, and weekdays from Monday to Sunday. The average price
 * leaves the free gigs out; it is null, like the most expensive gig, when every gig was free.
 */
public record InsightsResponse(
        List<Long> months,
        List<Long> weekdays,
        int longestMonthStreak,
        List<YearStat> newBandsPerYear,
        List<RatedBand> bestRatedBands,
        List<CityStat> topCities,
        List<YearSpending> spendingPerYear,
        Double averagePrice,
        PricedGig mostExpensiveGig
) {
}
