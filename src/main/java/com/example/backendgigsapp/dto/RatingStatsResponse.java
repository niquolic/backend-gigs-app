package com.example.backendgigsapp.dto;

import java.util.List;

/** The average is null when no gig is rated. The distribution only contains the ratings in use. */
public record RatingStatsResponse(Double average, long count, List<RatingStat> distribution) {
}
