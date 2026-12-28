package com.example.backendgigsapp.dto;

import java.util.List;

/**
 * A year of gigs. complete is false for the current year. newBands counts the artists never seen before that year.
 * What nothing can be said about is null: the best gig without a rating, for example.
 */
public record RecapResponse(
        int year,
        boolean complete,
        Totals totals,
        long previousYearGigs,
        long newBands,
        List<Long> months,
        List<BandStat> topBands,
        VenueStat topVenue,
        PublicGig firstGig,
        PublicGig lastGig,
        PublicGig bestGig
) {
    public record Totals(long gigs, long bands, long venues, long cities, long countries, double spent,
                         Double averageRating) {
    }
}
