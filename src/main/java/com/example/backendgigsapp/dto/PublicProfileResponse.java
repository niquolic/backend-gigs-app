package com.example.backendgigsapp.dto;

import java.util.List;

/** Everything the other users see of a user. New fields need care: anyone can create an account. */
public record PublicProfileResponse(
        String login,
        /* Whether the reader is the owner. */
        boolean own,
        /* Whether the owner supports the project and lets it show. */
        boolean supporter,
        /* Whether the reader follows the owner. */
        boolean followed,
        long followers,
        long totalGigs,
        long totalBands,
        long gigsThisYear,
        Double averageRating,
        List<BandStat> topBands,
        List<VenueStat> topVenues,
        List<YearStat> gigsPerYear,
        /* Soonest first. Empty when their owner keeps them private. */
        List<PublicGig> upcoming,
        /* First page of the past gigs. */
        PublicGigsPageResponse gigs
) {
}
